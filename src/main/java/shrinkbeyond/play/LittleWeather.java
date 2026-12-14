package shrinkbeyond.play;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;

/**
 * Little water, ice and snow feel the light and the weather as big ones do: ice and snow melt in bright light, water
 * under the open sky freezes where it is cold, and snow and rain come down on what is little.
 */
public final class LittleWeather {
	private LittleWeather() {
	}

	/** Ice and snow in a block of pixels melt by the light there, at the block's random tick. */
	public static void randomTick(ServerLevel level, BlockPos pos) {
		// Ice goes in a little less light than snow.
		int light = level.getBrightness(LightLayer.BLOCK, pos);
		if (light <= 10 || !(level.getBlockEntity(pos) instanceof PixelBlockEntity entity)) {
			return;
		}
		PixelGrid grid = entity.grid();
		if (grid.counts().keySet().stream().noneMatch(state -> state.is(Blocks.ICE) || state.is(Blocks.SNOW))) {
			return;
		}
		Pixel melted = level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, pos) ? Pixel.AIR : Pixel.built(Blocks.WATER.defaultBlockState());
		PixelLevel pixels = new PixelLevel(level);
		BlockPos first = new PixelRegion(pos, 0, 1).first();
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			BlockState state = grid.get(i);
			if (state.is(Blocks.ICE)) {
				pixels.set(first.offset(i & 15, i >> 8, i >> 4 & 15), melted);
			} else if (state.is(Blocks.SNOW) && light > 11) {
				pixels.set(first.offset(i & 15, i >> 8, i >> 4 & 15), Pixel.AIR);
			}
		}
		Support.settle(level, pixels, null);
	}

	/**
	 * The weather the game has now and then for a column of blocks, for every column of pixels in it where the highest
	 * block is made of pixels. Each pixel gets it as often as a whole block does.
	 */
	public static void precipitate(ServerLevel level, BlockPos column) {
		BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column).below();
		if (!(level.getBlockEntity(top) instanceof PixelBlockEntity) || !level.isAreaLoaded(top, 1)) {
			return;
		}
		Biome biome = level.getBiome(top).value();
		boolean cold = biome.coldEnoughToSnow(top, level.getSeaLevel());
		Biome.Precipitation falling = level.isRaining() ? biome.getPrecipitationAt(top, level.getSeaLevel()) : Biome.Precipitation.NONE;
		if (!cold && falling == Biome.Precipitation.NONE) {
			return;
		}
		int deepest = cold && level.isRaining() ? Math.min(level.getGameRules().get(GameRules.MAX_SNOW_ACCUMULATION_HEIGHT), 8) : 0;
		PixelLevel pixels = new PixelLevel(level);
		BlockPos first = new PixelRegion(top, 0, 1).first();
		// Decided for all of them before anything changes, so that water freezes from the edges in.
		Map<BlockPos, BlockState> changes = new HashMap<>();
		for (int x = 0; x < PixelGrid.SIZE; x++) {
			for (int z = 0; z < PixelGrid.SIZE; z++) {
				BlockPos surface = surface(pixels, first.offset(x, PixelGrid.SIZE - 1, z));
				if (surface == null) {
					continue;
				}
				Pixel pixel = pixels.pixel(surface);
				BlockState state = pixel.state();
				boolean dim = level.getBrightness(LightLayer.BLOCK, PixelLevel.blockOf(surface)) < 10;
				if (pixel.isBuilt() && state.getBlock() instanceof LiquidBlock && state.getFluidState().isSource() && state.getFluidState().is(FluidTags.WATER)) {
					if (cold && dim && atTheEdge(pixels, surface)) {
						changes.put(surface, Blocks.ICE.defaultBlockState());
					}
				} else if (pixel.isBuilt() && (state.is(Blocks.CAULDRON) || state.getBlock() instanceof LayeredCauldronBlock)) {
					BlockState filled = filled(level, state, falling);
					if (filled != null) {
						changes.put(surface, filled);
					}
				} else if (deepest > 0 && dim) {
					snowOn(level, pixels, top, surface.above(), deepest, changes);
				}
			}
		}
		if (changes.isEmpty()) {
			return;
		}
		changes.forEach((at, state) -> pixels.set(at, Pixel.built(state)));
		Support.settle(level, pixels, null);
	}

	/** Whether rain comes down on this pixel, with at most the block above its own one in between. */
	public static boolean rainsOn(ServerLevel level, BlockPos at) {
		BlockPos block = PixelLevel.blockOf(at);
		if (!level.isRainingAt(block.above()) && !level.isRainingAt(block.above(2))) {
			return false;
		}
		PixelLevel pixels = new PixelLevel(level);
		for (BlockPos over = at.above(); PixelLevel.blockOf(over).getY() < block.getY() + 2; over = over.above()) {
			BlockState state = pixels.getBlockState(over);
			if (Heightmap.Types.MOTION_BLOCKING.isOpaque().test(state)) {
				return false;
			}
		}
		return true;
	}

	/** The highest pixel under the open sky in this column that stops what falls, or null when it falls out below. */
	@Nullable
	private static BlockPos surface(PixelLevel pixels, BlockPos from) {
		BlockPos at = from;
		for (int i = 0; i < PixelGrid.SIZE * 2; i++, at = at.below()) {
			// Snow lies on what is under it, however high it already is.
			BlockState state = pixels.getBlockState(at);
			if (!state.is(Blocks.SNOW) && (!state.getCollisionShape(pixels, at).isEmpty() || !pixels.getFluidState(at).isEmpty())) {
				return at;
			}
		}
		return null;
	}

	private static boolean atTheEdge(PixelLevel pixels, BlockPos at) {
		for (Direction side : Direction.Plane.HORIZONTAL) {
			if (!pixels.getFluidState(at.relative(side)).is(FluidTags.WATER)) {
				return true;
			}
		}
		return false;
	}

	private static void snowOn(ServerLevel level, PixelLevel pixels, BlockPos top, BlockPos at, int deepest, Map<BlockPos, BlockState> changes) {
		BlockPos block = PixelLevel.blockOf(at);
		boolean little = level.getBlockEntity(block) instanceof PixelBlockEntity;
		if (block.getY() > top.getY()) {
			// Where the top of a block is all there, the game lays its own snow on it.
			if (!little && (!level.getBlockState(block).isAir() || Block.isFaceFull(level.getBlockState(top).getCollisionShape(level, top), Direction.UP))) {
				return;
			}
		} else if (!little) {
			// Not into a big block further down, which would make pixels of it.
			return;
		}
		if (!pixels.canChange(at)) {
			return;
		}
		BlockState there = pixels.pixel(at).state();
		if (there.is(Blocks.SNOW)) {
			if (there.getValue(SnowLayerBlock.LAYERS) < deepest) {
				changes.put(at, there.cycle(SnowLayerBlock.LAYERS));
			}
		} else if (there.isAir() && Blocks.SNOW.defaultBlockState().canSurvive(pixels, at)) {
			changes.put(at, Blocks.SNOW.defaultBlockState());
		}
	}

	/** What rain or snow makes of a little cauldron, or null when nothing this time. */
	@Nullable
	private static BlockState filled(ServerLevel level, BlockState cauldron, Biome.Precipitation falling) {
		boolean snow = falling == Biome.Precipitation.SNOW;
		if (falling == Biome.Precipitation.NONE || level.getRandom().nextFloat() >= (snow ? 0.1F : 0.05F)) {
			return null;
		}
		if (cauldron.is(Blocks.CAULDRON)) {
			return (snow ? Blocks.POWDER_SNOW_CAULDRON : Blocks.WATER_CAULDRON).defaultBlockState();
		}
		boolean same = cauldron.is(snow ? Blocks.POWDER_SNOW_CAULDRON : Blocks.WATER_CAULDRON);
		return same && !((LayeredCauldronBlock) cauldron.getBlock()).isFull(cauldron) ? cauldron.cycle(LayeredCauldronBlock.LEVEL) : null;
	}
}
