package shrinkbeyond.play;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PathBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.TinyWater;

/**
 * Little torches, flowers and the like lose their hold when what held them goes, also when that was a big block, and
 * come off as tiny items.
 */
public final class Support {
	/** More than this many in a row can only be things switching each other forever. */
	private static final int MOST_UPDATES = 8192;

	private record Update(BlockPos at, Direction from) {
	}

	private Support() {
	}

	/** Looks at the little things against these sides of a block of pixels, one bit a direction. */
	public static void check(ServerLevel level, BlockPos pos, int sides) {
		// A block the hidden world runs has its things come off there.
		if (Circuits.runs(level, pos) || !(level.getBlockEntity(pos) instanceof PixelBlockEntity entity) || !entity.grid().hasBuildings()) {
			return;
		}
		PixelGrid grid = entity.grid();
		BlockPos first = new PixelRegion(pos, 0, 1).first();
		Deque<Update> updates = new ArrayDeque<>();
		for (Direction side : Direction.values()) {
			if ((sides & 1 << side.ordinal()) == 0 || !level.isLoaded(pos.relative(side))) {
				continue;
			}
			int depth = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? PixelGrid.SIZE - 1 : 0;
			for (int a = 0; a < PixelGrid.SIZE; a++) {
				for (int b = 0; b < PixelGrid.SIZE; b++) {
					BlockPos at = switch (side.getAxis()) {
						case X -> first.offset(depth, a, b);
						case Y -> first.offset(a, depth, b);
						case Z -> first.offset(a, b, depth);
					};
					if (grid.pixel(at.getX() & 15, at.getY() & 15, at.getZ() & 15).isBuilt()) {
						updates.add(new Update(at, side));
					}
				}
			}
		}

		PixelLevel pixels = new PixelLevel(level);
		for (int i = 0; i < MOST_UPDATES && !updates.isEmpty(); i++) {
			Update update = updates.poll();
			Pixel pixel = pixels.pixel(update.at);
			if (!pixel.isBuilt()) {
				continue;
			}
			BlockPos next = update.at.relative(update.from);
			BlockState state = pixel.state().updateShape(pixels, pixels, update.at, update.from, next, pixels.getBlockState(next), pixels.getRandom());
			// Cactus and sugar cane only break a moment later, and little things do not get one.
			if (!state.isAir() && !LittleFalling.isStalactite(state) && !state.canSurvive(pixels, update.at)) {
				state = state.getBlock() instanceof FarmlandBlock || state.getBlock() instanceof PathBlock
					? Blocks.DIRT.defaultBlockState()
					: Blocks.AIR.defaultBlockState();
			}
			// What was wet leaves its water behind.
			if (state.isAir()) {
				state = pixel.state().getFluidState().createLegacyBlock();
			}
			if (state != pixel.state()) {
				pixels.set(update.at, Pixel.built(state));
				for (Direction direction : Direction.values()) {
					updates.add(new Update(update.at.relative(direction), direction.getOpposite()));
				}
			}
		}
		if (pixels.after().isEmpty() || !pixels.write()) {
			return;
		}
		dropLoose(level, pixels, Set.of());
	}

	/**
	 * Writes changes that are not digging. What they hold up comes off and falls to the floor.
	 *
	 * @param player who does it, or null when nobody does. Nothing happens when that would take something off land they may
	 *     not change.
	 * @return false when nothing happened
	 */
	public static boolean settle(Level level, PixelLevel pixels, @Nullable Player player) {
		return settle(level, pixels, player, Set.of());
	}

	/** The same for what anyone may do to a little block, like eating a cake. Only what comes off along with it is asked for. */
	static boolean use(Level level, PixelLevel pixels, Player player) {
		return settle(level, pixels, player, Set.copyOf(pixels.after().keySet()));
	}

	private static boolean settle(Level level, PixelLevel pixels, @Nullable Player player, Set<BlockPos> free) {
		Set<BlockPos> meant = Set.copyOf(pixels.after().keySet());
		pixels.updateNeighbours();
		if (player != null && !PixelActions.mayTakeAway(player, pixels, free) || !pixels.write()) {
			return false;
		}
		if (level instanceof ServerLevel server) {
			dropLoose(server, pixels, meant);
		}
		return true;
	}

	/** What is gone now falls to the floor, other than in these pixels. */
	private static void dropLoose(ServerLevel level, PixelLevel pixels, Set<BlockPos> except) {
		pixels.before().forEach((at, pixel) -> {
			BlockState now = pixels.after().get(at).state();
			if (pixel.isBuilt() && !TinyWater.isLiquid(pixel.state()) && (now.isAir() || TinyWater.isLiquid(now)) && !except.contains(at)) {
				drop(level, PixelLevel.blockOf(at), PixelGrid.index(at.getX() & 15, at.getY() & 15, at.getZ() & 15), pixel.state());
			}
		});
	}

	/** Fire takes a block with all that is in it, but little things that do not burn are left behind. */
	public static void burnt(ServerLevel level, BlockPos pos, PixelGrid grid) {
		if (!grid.hasBuildings()) {
			return;
		}
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			Pixel pixel = grid.pixel(i);
			if (pixel.isBuilt() && pixel.state().getFlammability(level, pos, Direction.UP) == 0) {
				drop(level, pos, i, pixel.state());
			}
		}
	}

	private static void drop(ServerLevel level, BlockPos pos, int index, BlockState state) {
		TinyDrops.drop(level, new PixelRegion(pos, index, 1), Materials.ofBuilt(level, pos, state, null, ItemStack.EMPTY));
	}
}
