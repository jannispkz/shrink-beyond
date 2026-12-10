package shrinkbeyond.pixel;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The drops of water that tiny players pour. To anyone small enough they are water to swim in. */
public final class TinyWater {
	/** How full the topmost drop is, as with the water of a big block. */
	private static final double TOP = 8.0 / 9.0;

	private TinyWater() {
	}

	private static boolean isAt(BlockGetter level, BlockPos pixel) {
		return level.getBlockEntity(PixelLevel.blockOf(pixel)) instanceof PixelBlockEntity pixels
			&& pixels.grid().get(pixel.getX() & 15, pixel.getY() & 15, pixel.getZ() & 15).is(Blocks.WATER);
	}

	/** How high up the water in this pixel reaches, in blocks. */
	private static double surface(BlockGetter level, BlockPos pixel) {
		return (pixel.getY() + (isAt(level, pixel.above()) ? 1.0 : TOP)) / PixelGrid.SIZE;
	}

	/** Whether this spot is under water that is made of drops. */
	public static boolean covers(BlockGetter level, Vec3 spot) {
		BlockPos pixel = BlockPos.containing(spot.scale(PixelGrid.SIZE));
		return isAt(level, pixel) && spot.y < surface(level, pixel);
	}

	/** How deep something with this box stands in drops of water, or -1 when it touches none. */
	public static double depth(BlockGetter level, AABB box) {
		AABB pixels = new AABB(box.getMinPosition().scale(PixelGrid.SIZE), box.getMaxPosition().scale(PixelGrid.SIZE));
		double deepest = -1.0;
		for (BlockPos pixel : BlockPos.betweenClosed(
			BlockPos.containing(pixels.minX, pixels.minY, pixels.minZ), BlockPos.containing(pixels.maxX, pixels.maxY, pixels.maxZ)
		)) {
			if (isAt(level, pixel)) {
				double above = surface(level, pixel) - box.minY;
				if (above >= 0.0) {
					deepest = Math.max(deepest, above);
				}
			}
		}
		return deepest;
	}
}
