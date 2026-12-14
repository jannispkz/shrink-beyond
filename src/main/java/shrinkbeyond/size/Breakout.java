package shrinkbeyond.size;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.BlockCollisions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.config.Settings;
import shrinkbeyond.giant.Protection;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.play.PixelActions;

/**
 * Growing where there is no room for it: whatever is in the way breaks. For someone tiny that is whole blocks, for a
 * speck on the way to tiny it is single pixels.
 */
final class Breakout {
	private static final double SKIN = 1.0E-4;

	private Breakout() {
	}

	/**
	 * Where to come up, breaking as little as possible and as close by as possible. Empty when they may not break what
	 * is in the way, or nobody can.
	 *
	 * @param gone a block that is already as good as broken
	 */
	static Optional<Vec3> find(ServerPlayer player, Vec3 feet, double scale, @Nullable BlockPos gone) {
		if (!player.mayBuild() || !Settings.ofServer().burstOut()) {
			return Optional.empty();
		}
		EntityDimensions size = player.getDefaultDimensions(Pose.STANDING).scale((float) scale);
		Vec3 best = null;
		double least = Double.MAX_VALUE;
		for (int up = 0; up <= 16; up += 2) {
			for (int x = -4; x <= 4; x++) {
				for (int z = -4; z <= 4; z++) {
					Vec3 offset = new Vec3(x / 10.0, up / 16.0, z / 10.0).scale(scale);
					Vec3 spot = feet.add(offset);
					// One block more to break is worse than any spot further away.
					double cost = offset.lengthSqr() / (scale * scale);
					if (cost >= least || !offset.equals(Vec3.ZERO) && !TinySize.canSee(player, feet.add(0.0, player.getEyeHeight(), 0.0), spot, gone)) {
						continue;
					}
					int broken = inTheWay(player, size.makeBoundingBox(spot), scale, gone);
					if (broken >= 0 && cost + 10.0 * broken < least) {
						best = spot;
						least = cost + 10.0 * broken;
					}
				}
			}
		}
		return Optional.ofNullable(best);
	}

	/** How much has to go for this body to fit, or -1 when some of it has to stay. */
	private static int inTheWay(ServerPlayer player, AABB body, double scale, @Nullable BlockPos gone) {
		Level level = player.level();
		int count = 0;
		for (BlockPos pos : touched(level, scale == 1.0 ? null : player, body)) {
			if (pos.equals(gone)) {
				continue;
			}
			if (level.getBlockState(pos).getDestroySpeed(level, pos) < 0.0F || !Protection.letsChange(player, pos)) {
				return -1;
			}
			if (scale == 1.0) {
				count++;
				continue;
			}
			PixelGrid grid = Shells.diggable(level, pos);
			if (grid == null) {
				return -1;
			}
			for (BlockPos pixel : pixels(pos, grid, body)) {
				if (grid.get(index(pixel)).getDestroySpeed(level, pos) < 0.0F) {
					return -1;
				}
				count++;
			}
		}
		return count;
	}

	/** Breaks what this player touches at the size they are about to have. */
	static void open(ServerPlayer player, double scale, double to) {
		ServerLevel level = player.serverLevel();
		AABB body = player.getDefaultDimensions(Pose.STANDING).scale((float) scale).makeBoundingBox(player.position());
		// Full size again, they bump into what was hollow to them.
		for (BlockPos pos : touched(level, scale == 1.0 ? null : player, body)) {
			BlockState state = level.getBlockState(pos);
			if (state.getDestroySpeed(level, pos) < 0.0F || !player.mayBuild() || !Protection.letsChange(player, pos)) {
				continue;
			}
			if (to == 1.0) {
				level.destroyBlock(pos, !player.hasInfiniteMaterials(), player);
				continue;
			}
			PixelGrid grid = Shells.diggable(level, pos);
			if (grid != null) {
				for (BlockPos pixel : pixels(pos, grid, body)) {
					PixelActions.breakOut(player, PixelRegion.of(pixel));
				}
			}
		}
	}

	private static Set<BlockPos> touched(Level level, @Nullable Entity entity, AABB body) {
		Set<BlockPos> touched = new HashSet<>();
		new BlockCollisions<>(level, entity, body.deflate(SKIN * body.getXsize()), false, (pos, shape) -> pos.immutable()).forEachRemaining(touched::add);
		return touched;
	}

	/** The pixels of this block that the body reaches into, with positions that count pixels. */
	private static Set<BlockPos> pixels(BlockPos block, PixelGrid grid, AABB body) {
		AABB box = body.deflate(SKIN * body.getXsize());
		Set<BlockPos> found = new HashSet<>();
		for (BlockPos pixel : BlockPos.betweenClosed(
			pixel(box.minX), pixel(box.minY), pixel(box.minZ), pixel(box.maxX), pixel(box.maxY), pixel(box.maxZ))) {
			if (PixelLevel.blockOf(pixel).equals(block) && grid.isFilled(index(pixel))) {
				found.add(pixel.immutable());
			}
		}
		return found;
	}

	private static int pixel(double at) {
		return Mth.floor(at * PixelGrid.SIZE);
	}

	private static int index(BlockPos pixel) {
		return PixelGrid.index(pixel.getX() & 15, pixel.getY() & 15, pixel.getZ() & 15);
	}
}
