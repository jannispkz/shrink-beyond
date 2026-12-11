package shrinkbeyond.pixel;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The water that tiny players pour. To anyone small enough it is water to swim in, and its current takes them along. */
public final class TinyWater {
	private TinyWater() {
	}

	private static boolean isAt(BlockGetter level, BlockPos pixel) {
		return level.getBlockEntity(PixelLevel.blockOf(pixel)) instanceof PixelBlockEntity pixels
			// Little kelp and the like stand in water too, and would be bubbles of air in it otherwise.
			&& pixels.grid().get(pixel.getX() & 15, pixel.getY() & 15, pixel.getZ() & 15).getFluidState().is(FluidTags.WATER);
	}

	/** How high up the water in this pixel reaches, in blocks. */
	private static double surface(BlockGetter level, BlockPos pixel) {
		return (pixel.getY() + (isAt(level, pixel.above()) ? 1.0 : fluidAt(level, pixel).getOwnHeight())) / PixelGrid.SIZE;
	}

	private static FluidState fluidAt(BlockGetter level, BlockPos pixel) {
		return level.getBlockEntity(PixelLevel.blockOf(pixel)) instanceof PixelBlockEntity pixels
			? pixels.grid().get(pixel.getX() & 15, pixel.getY() & 15, pixel.getZ() & 15).getFluidState()
			: Fluids.EMPTY.defaultFluidState();
	}

	/** Which way the water pulls at something with this box, or nothing when it stands still. */
	public static Vec3 current(Level level, AABB box) {
		AABB pixels = new AABB(box.getMinPosition().scale(PixelGrid.SIZE), box.getMaxPosition().scale(PixelGrid.SIZE));
		Vec3 pull = Vec3.ZERO;
		PixelLevel view = null;
		for (BlockPos pixel : BlockPos.betweenClosed(
			BlockPos.containing(pixels.minX, pixels.minY, pixels.minZ), BlockPos.containing(pixels.maxX, pixels.maxY, pixels.maxZ)
		)) {
			if (isAt(level, pixel) && surface(level, pixel) >= box.minY) {
				view = view == null ? new PixelLevel(level) : view;
				pull = pull.add(view.getFluidState(pixel).getFlow(view, pixel));
			}
		}
		return pull.lengthSqr() > 1.0E-6 ? pull.normalize() : Vec3.ZERO;
	}

	/** Whether this spot is under water that is made of drops. */
	public static boolean covers(BlockGetter level, Vec3 spot) {
		BlockPos pixel = BlockPos.containing(spot.scale(PixelGrid.SIZE));
		return isAt(level, pixel) && spot.y < surface(level, pixel);
	}

	/** Where the water of drops that covers this spot ends, or not a number when it covers none. */
	public static double top(BlockGetter level, Vec3 spot) {
		if (!covers(level, spot)) {
			return Double.NaN;
		}
		BlockPos pixel = BlockPos.containing(spot.scale(PixelGrid.SIZE));
		while (isAt(level, pixel.above())) {
			pixel = pixel.above();
		}
		return surface(level, pixel);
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
