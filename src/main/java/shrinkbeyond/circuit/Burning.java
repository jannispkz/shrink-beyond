package shrinkbeyond.circuit;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.Pixels;

/**
 * Little fire is the game's own fire in the hidden world. This adds what it cannot know there: where it rains, how much
 * is burning already, and that what burns away leaves nothing behind.
 */
public final class Burning {
	/** How many blocks of a world can have little flames in them at once, so that a fire cannot run the server down. */
	public static final int MOST = 48;
	/** How often rain gets a go at a flame, which is about as often as a flame looks around. */
	private static final int RAIN_EVERY = 35;

	/** Pixels of the hidden world that fire took just now. */
	private static final LongOpenHashSet BURNT = new LongOpenHashSet();

	private Burning() {
	}

	public static void burnt(BlockPos hidden) {
		BURNT.add(hidden.asLong());
	}

	static boolean wasBurnt(BlockPos hidden) {
		return BURNT.contains(hidden.asLong());
	}

	static void forget() {
		BURNT.clear();
	}

	/** How a flame is kept out here. How old it is only matters where it burns. */
	static Pixel flame(BlockState fire) {
		return Pixel.built(fire.setValue(FireBlock.AGE, 0));
	}

	/** Whether this is a flame that is there already, which must not be made young again. */
	static boolean isSameFlame(BlockState there, BlockState wanted) {
		return there != null && there.getBlock() instanceof FireBlock && wanted.getBlock() == there.getBlock();
	}

	/** Keeps count of the blocks that burn, and puts out what is one too many. */
	static void count(ServerLevel level, Set<BlockPos> burning, BlockPos pos) {
		if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof PixelBlockEntity pixels) || pixels.isRemoved() || !pixels.grid().hasFire()) {
			burning.remove(pos);
		} else if (burning.size() < MOST || burning.contains(pos)) {
			burning.add(pos);
		} else {
			douse(level, pos, pixels.grid(), i -> true);
		}
	}

	/** It does not rain in the hidden world, so rain is looked for where the flames really are. */
	static void rain(ServerLevel level, Set<BlockPos> burning) {
		// Like the game's own fire, none of this happens while fire is told to keep still.
		if (!level.isRaining() || level.getGameTime() % RAIN_EVERY != 0 || !level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK)) {
			return;
		}
		RandomSource random = level.random;
		for (BlockPos pos : List.copyOf(burning)) {
			if (level.getChunkSource().isPositionTicking(ChunkPos.asLong(pos)) && level.isRainingAt(pos.above()) && level.getBlockEntity(pos) instanceof PixelBlockEntity pixels) {
				PixelGrid grid = pixels.grid();
				douse(level, pos, grid, i -> isInTheOpen(level, pos, grid, i) && random.nextFloat() < 0.35F);
			}
		}
	}

	/** Nothing little over it, and nothing under it that keeps burning whatever the weather. */
	private static boolean isInTheOpen(ServerLevel level, BlockPos pos, PixelGrid grid, int index) {
		for (int above = index + PixelGrid.SIZE * PixelGrid.SIZE; above < PixelGrid.VOLUME; above += PixelGrid.SIZE * PixelGrid.SIZE) {
			if (!grid.get(above).isAir() && !(grid.get(above).getBlock() instanceof FireBlock)) {
				return false;
			}
		}
		int below = index - PixelGrid.SIZE * PixelGrid.SIZE;
		PixelGrid next = below >= 0 ? grid : level.getBlockEntity(pos.below()) instanceof PixelBlockEntity pixels ? pixels.grid() : null;
		BlockState under = next == null ? level.getBlockState(pos.below()) : next.get(Math.floorMod(below, PixelGrid.VOLUME));
		return !under.isFireSource(level, pos.below(), Direction.UP);
	}

	private static void douse(ServerLevel level, BlockPos pos, PixelGrid grid, IntPredicate which) {
		PixelGrid.Editor editor = null;
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			if (grid.get(i).getBlock() instanceof FireBlock && which.test(i)) {
				if (editor == null) {
					editor = grid.edit();
				}
				editor.set(i, Pixel.AIR);
			}
		}
		if (editor != null) {
			Pixels.write(level, pos, editor.build());
		}
	}
}
