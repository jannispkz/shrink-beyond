package shrinkbeyond.giant;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.Sounds;

/**
 * Ice does not carry the bigger giants. A sheet of it with water underneath gives way under their weight, and ahead of
 * them where they wade through it. Ice lying on the ground holds, and so does an iceberg that is thick enough.
 */
final class ThinIce {
	/** The thickest sheet that still breaks, under the second size and under the biggest. */
	private static final int HUGE_BREAKS = 2;
	private static final int COLOSSAL_BREAKS = 8;
	/** How far beyond their feet it cracks, where they stand and where they are heading. */
	private static final double AROUND = 0.5;
	private static final double AHEAD = 3.0;
	/** The most a crack runs on past that, so that the hole is not a square. */
	private static final double RAGGED = 3.0;
	private static final SimplexNoise CRACKS = new SimplexNoise(new LegacyRandomSource(53L));

	private ThinIce() {
	}

	/**
	 * @param way how far the giant has just walked
	 * @return whether it gave way under their feet
	 */
	static boolean crack(ServerPlayer giant, Vec3 way) {
		ServerLevel level = giant.level();
		double scale = GiantSize.scaleOf(giant);
		int floor = Mth.floor(giant.getY() + 0.01);
		// Wading through it, the sheet is at their shins or higher.
		int up = floor + (int) (giant.getBbHeight() * 0.7);
		// The biggest are drawn wider than the part of them that bumps into things.
		double half = Math.max(giant.getBbWidth() * 0.5, scale * 0.25);
		int thickest = GiantSize.isColossal(giant) ? COLOSSAL_BREAKS : HUGE_BREAKS;
		double furthest = half + AHEAD + RAGGED;

		boolean gone = false;
		boolean underneath = false;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int column = Mth.floor(giant.getX() - furthest); column <= Mth.floor(giant.getX() + furthest); column++) {
			for (int row = Mth.floor(giant.getZ() - furthest); row <= Mth.floor(giant.getZ() + furthest); row++) {
				double x = column + 0.5 - giant.getX();
				double z = row + 0.5 - giant.getZ();
				double margin = way.x * x + way.z * z > 0.0 ? AHEAD : AROUND;
				double edge = Math.clamp(1.2 + 2.0 * CRACKS.get(column * 0.3, row * 0.3) + CRACKS.get(column * 0.9 + 40.0, row * 0.9), 0.0, RAGGED);
				if (Math.max(Math.abs(x), Math.abs(z)) - 0.5 > half + margin + edge) {
					continue;
				}
				int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING, column, row);
				for (int y = Math.min(up, surface - 1); y >= floor - 1; y--) {
					if (!isIce(level, pos.set(column, y, row))) {
						continue;
					}
					int top = y;
					while (isIce(level, pos.setY(top + 1))) {
						top++;
					}
					int bottom = y;
					while (isIce(level, pos.setY(bottom - 1))) {
						bottom--;
					}
					y = bottom;
					if (top - bottom >= thickest || !level.getFluidState(pos.setY(bottom - 1)).is(FluidTags.WATER)) {
						continue;
					}
					// From the bottom up, with the water following.
					for (int at = bottom; at <= top; at++) {
						pos.setY(at);
						if (!Crushing.mayBreak(giant, pos)) {
							break;
						}
						BlockState state = level.getBlockState(pos);
						if (level.getRandom().nextInt(15) == 0) {
							level.levelEvent(2001, pos, Block.getId(state));
						}
						level.setBlock(pos, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
						gone = true;
						underneath |= at < floor;
					}
				}
			}
		}
		if (gone) {
			// Loud enough to reach their own ears, far above.
			level.playSound(null, giant.getX(), giant.getY(), giant.getZ(), Sounds.of(SoundEvents.GLASS.breakSound()), SoundSource.BLOCKS,
				(float) Math.max(4.0, scale / 6.0), 0.5F);
		}
		return underneath;
	}

	private static boolean isIce(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).is(BlockTags.ICE);
	}
}
