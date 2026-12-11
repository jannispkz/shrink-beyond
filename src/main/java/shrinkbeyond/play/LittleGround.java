package shrinkbeyond.play;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SnowyDirtBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LightEngine;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;

/**
 * Grass and mycelium spread over little dirt and die under things, by the rules of the game. It is looked at when the
 * game gives the block of pixels a random tick, and every pixel in it has its turn then, so each one changes as often
 * as a whole block does.
 */
public final class LittleGround {
	private LittleGround() {
	}

	public static void randomTick(ServerLevel level, BlockPos pos, RandomSource random) {
		if (!(level.getBlockEntity(pos) instanceof PixelBlockEntity entity)) {
			return;
		}
		boolean grass = false;
		boolean dirt = false;
		for (BlockState material : entity.grid().counts().keySet()) {
			grass |= spreads(material);
			dirt |= material.is(Blocks.DIRT);
		}
		// Not when the chunks around are missing, as the game does not either.
		if (!(grass || dirt) || !level.isAreaLoaded(pos, 1)) {
			return;
		}
		PixelLevel pixels = new PixelLevel(level);
		BlockPos first = new PixelRegion(pos, 0, 1).first();
		Map<BlockPos, Pixel> changes = new HashMap<>();
		if (grass) {
			PixelGrid grid = entity.grid();
			for (int i = 0; i < PixelGrid.VOLUME; i++) {
				if (spreads(grid.get(i))) {
					BlockPos at = first.offset(i & 15, i >> 8, i >> 4 & 15);
					if (!canBeGrass(level, pixels, at, grid.get(i))) {
						changes.put(at, like(grid.pixel(i), Blocks.DIRT.defaultBlockState()));
					}
				}
			}
		}
		if (dirt) {
			spread(level, pixels, first, random, changes);
		}
		if (changes.isEmpty()) {
			return;
		}
		changes.forEach(pixels::set);
		pixels.updateNeighbours();
		pixels.write();
	}

	/** Every grass or mycelium pixel that reaches into this block gets its four tries, as a whole block does. */
	private static void spread(ServerLevel level, PixelLevel pixels, BlockPos first, RandomSource random, Map<BlockPos, Pixel> changes) {
		Map<BlockPos, Integer> light = new HashMap<>();
		// It spreads one to the side, one up and three down, so this is as far as it comes from.
		for (BlockPos source : BlockPos.betweenClosed(first.offset(-1, -1, -1), first.offset(16, 18, 16))) {
			BlockState state = pixels.pixel(source).state();
			if (!spreads(state) || light.computeIfAbsent(PixelLevel.blockOf(source), block -> brightness(level, block)) < 9) {
				continue;
			}
			for (int i = 0; i < 4; i++) {
				BlockPos target = source.offset(random.nextInt(3) - 1, random.nextInt(5) - 3, random.nextInt(3) - 1);
				if (!PixelLevel.blockOf(target).equals(PixelLevel.blockOf(first))) {
					continue;
				}
				Pixel there = pixels.pixel(target);
				BlockState spreading = state.getBlock().defaultBlockState();
				if (there.state().is(Blocks.DIRT) && canBeGrass(level, pixels, target, spreading)
					&& !pixels.getFluidState(target.above()).is(FluidTags.WATER)) {
					BlockState grown = spreading.setValue(SnowyDirtBlock.SNOWY, pixels.pixel(target.above()).state().is(Blocks.SNOW));
					changes.put(target.immutable(), like(there, grown));
				}
			}
		}
	}

	/** The light a pixel in this block may get, from in it or from above. */
	private static int brightness(ServerLevel level, BlockPos block) {
		return Math.max(level.getMaxLocalRawBrightness(block), level.getMaxLocalRawBrightness(block.above()));
	}

	private static boolean spreads(BlockState state) {
		return state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.MYCELIUM);
	}

	/** A piece of a big block stays a piece, and a little block somebody put there stays one. */
	private static Pixel like(Pixel old, BlockState state) {
		return old.isBuilt() ? Pixel.built(state) : Pixel.natural(state);
	}

	/** Whether what is above lets grass live, see SpreadingSnowyDirtBlock. */
	private static boolean canBeGrass(ServerLevel level, PixelLevel pixels, BlockPos at, BlockState grass) {
		BlockPos above = at.above();
		if (!pixels.canChange(above)) {
			BlockPos block = PixelLevel.blockOf(above);
			BlockState big = level.getBlockState(block);
			return big.getFluidState().getAmount() < 8 && !big.isSolidRender(level, block);
		}
		Pixel pixel = pixels.pixel(above);
		BlockState state = pixel.state();
		if (state.isAir() || state.is(Blocks.SNOW) && state.getValue(SnowLayerBlock.LAYERS) == 1) {
			return true;
		}
		// A piece of a big block is a cube to anything under it.
		if (!pixel.isBuilt()) {
			return !state.canOcclude();
		}
		return state.getFluidState().getAmount() < 8
			&& LightEngine.getLightBlockInto(pixels, grass, at, state, above, Direction.UP, state.getLightBlock(pixels, above)) < pixels.getMaxLightLevel();
	}
}
