package shrinkbeyond.pixel;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The water that tiny players pour, and the water in a big cauldron. To anyone small enough it is water to swim in, and
 * its current takes them along. Their lava is the same to them as big lava is to everyone.
 */
public final class TinyWater {
	private TinyWater() {
	}

	/** Whether a pixel of this is nothing but water or lava, which a column of bubbles is too. */
	public static boolean isLiquid(BlockState state) {
		return state.getBlock() instanceof LiquidBlock || state.is(Blocks.BUBBLE_COLUMN);
	}

	private static boolean isAt(BlockGetter level, BlockPos pixel, Block liquid) {
		if (!(level.getBlockEntity(PixelLevel.blockOf(pixel)) instanceof PixelBlockEntity pixels)) {
			return liquid == Blocks.WATER && isInCauldron(level, pixel);
		}
		BlockState state = pixels.grid().get(pixel.getX() & 15, pixel.getY() & 15, pixel.getZ() & 15);
		// Little kelp and the like stand in water too, and would be bubbles of air in it otherwise.
		return liquid == Blocks.WATER ? state.getFluidState().is(FluidTags.WATER) : state.is(liquid);
	}

	/** Whether this pixel is in the water of a big cauldron, which fills the inside up to a height the game draws it at. */
	private static boolean isInCauldron(BlockGetter level, BlockPos pixel) {
		int x = pixel.getX() & 15;
		int y = pixel.getY() & 15;
		int z = pixel.getZ() & 15;
		if (x < 2 || x > 13 || z < 2 || z > 13 || y < 4) {
			return false;
		}
		BlockState state = level.getBlockState(PixelLevel.blockOf(pixel));
		return state.is(Blocks.WATER_CAULDRON) && y < 6 + 3 * state.getValue(LayeredCauldronBlock.LEVEL);
	}

	/** How high up the liquid in this pixel reaches, in blocks. */
	private static double surface(BlockGetter level, BlockPos pixel, Block liquid) {
		FluidState fluid = fluidAt(level, pixel);
		// The water of a cauldron has no fluid of its own, and ends right at the top of its pixel.
		return (pixel.getY() + (isAt(level, pixel.above(), liquid) || fluid.isEmpty() ? 1.0 : fluid.getOwnHeight())) / PixelGrid.SIZE;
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
			if (isAt(level, pixel, Blocks.WATER) && surface(level, pixel, Blocks.WATER) >= box.minY) {
				view = view == null ? new PixelLevel(level) : view;
				pull = pull.add(view.getFluidState(pixel).getFlow(view, pixel));
			}
		}
		return pull.lengthSqr() > 1.0E-6 ? pull.normalize() : Vec3.ZERO;
	}

	/** Whether this spot is under water that is made of drops. */
	public static boolean covers(BlockGetter level, Vec3 spot) {
		return covers(level, spot, Blocks.WATER);
	}

	/** Where the water of drops that covers this spot ends, or not a number when it covers none. */
	public static double top(BlockGetter level, Vec3 spot) {
		if (!covers(level, spot)) {
			return Double.NaN;
		}
		BlockPos pixel = BlockPos.containing(spot.scale(PixelGrid.SIZE));
		while (isAt(level, pixel.above(), Blocks.WATER)) {
			pixel = pixel.above();
		}
		return surface(level, pixel, Blocks.WATER);
	}

	/** The same for water, lava or powder snow. */
	public static boolean covers(BlockGetter level, Vec3 spot, Block liquid) {
		BlockPos pixel = BlockPos.containing(spot.scale(PixelGrid.SIZE));
		return isAt(level, pixel, liquid) && spot.y < surface(level, pixel, liquid);
	}

	/** How deep something with this box stands in drops of water, or -1 when it touches none. */
	public static double depth(BlockGetter level, AABB box) {
		return depth(level, box, Blocks.WATER);
	}

	/** How deep something with this box stands in drops of water or lava, or -1 when it touches none. */
	public static double depth(BlockGetter level, AABB box, Block liquid) {
		AABB pixels = new AABB(box.getMinPosition().scale(PixelGrid.SIZE), box.getMaxPosition().scale(PixelGrid.SIZE));
		double deepest = -1.0;
		for (BlockPos pixel : BlockPos.betweenClosed(
			BlockPos.containing(pixels.minX, pixels.minY, pixels.minZ), BlockPos.containing(pixels.maxX, pixels.maxY, pixels.maxZ)
		)) {
			if (isAt(level, pixel, liquid)) {
				double above = surface(level, pixel, liquid) - box.minY;
				if (above >= 0.0) {
					deepest = Math.max(deepest, above);
				}
			}
		}
		return deepest;
	}
}
