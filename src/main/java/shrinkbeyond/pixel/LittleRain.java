package shrinkbeyond.pixel;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The game stops rain at the top of a block, which is in mid air where a block was dug into or only has little things in
 * it. Rain and snow go on from there, to the first pixel in their way.
 */
public final class LittleRain {
	private LittleRain() {
	}

	/** How high up in the world rain and snow come to rest at this spot. */
	public static double floor(Level level, double x, double z) {
		int blockX = Mth.floor(x);
		int blockZ = Mth.floor(z);
		int pixelX = Mth.floor((x - blockX) * PixelGrid.SIZE) & 15;
		int pixelZ = Mth.floor((z - blockZ) * PixelGrid.SIZE) & 15;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, blockX, blockZ) - 1; y >= level.getMinBuildHeight(); y--) {
			pos.set(blockX, y, blockZ);
			if (level.getBlockEntity(pos) instanceof PixelBlockEntity pixels) {
				for (int pixelY = PixelGrid.SIZE - 1; pixelY >= 0; pixelY--) {
					if (stops(pixels.grid().get(pixelX, pixelY, pixelZ))) {
						return y + (double) (pixelY + 1) / PixelGrid.SIZE;
					}
				}
			} else if (stops(level.getBlockState(pos))) {
				return y + 1;
			}
		}
		return level.getMinBuildHeight();
	}

	/** What the game's own height of the rain counts. */
	private static boolean stops(BlockState state) {
		return state.blocksMotion() || !state.getFluidState().isEmpty();
	}

	/** Whether rain comes down on this one, who is small enough to be inside the block it stops at. */
	public static boolean wets(Entity entity) {
		Level level = entity.level();
		BlockPos pos = entity.blockPosition();
		if (!level.isRaining() || !level.dimensionType().hasSkyLight()
			|| level.getBiome(pos).value().getPrecipitationAt(pos) != Biome.Precipitation.RAIN) {
			return false;
		}
		return floor(level, entity.getX(), entity.getZ()) < entity.getBoundingBox().maxY - 1.0E-6;
	}
}
