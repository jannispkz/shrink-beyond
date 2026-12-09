package shrinkbeyond.interact;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.WaterloggedTransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.size.TinySize;

/**
 * Leaves, mangrove roots and copper grates are mostly holes. Tiny players walk into them from the side and can stand on
 * top of them. Inside there is always something to hold: jump to climb, sneak to sink, and otherwise stay put. That way
 * nobody drops through a whole tree.
 */
public final class Foliage {
	/** Whether the pixels of a block are nothing but foliage, which takes too long to work out every time. */
	private static final Map<PixelGrid, Boolean> PIXELS = Collections.synchronizedMap(new WeakHashMap<>());

	private Foliage() {
	}

	private static boolean isFoliage(BlockState state) {
		// The only blocks of that last class are the copper grates.
		return state.getBlock() instanceof LeavesBlock || state.getBlock() instanceof WaterloggedTransparentBlock || state.is(Blocks.MANGROVE_ROOTS);
	}

	/**
	 * What there is to stand on, or null when this is not foliage. Foliage that was dug into is still foliage, until
	 * somebody builds something in it.
	 */
	@Nullable
	public static VoxelShape shape(BlockGetter level, BlockPos pos, BlockState state) {
		if (state.getBlock() instanceof PixelBlock) {
			return level.getBlockEntity(pos) instanceof PixelBlockEntity pixels && PIXELS.computeIfAbsent(pixels.grid(), Foliage::isOnlyFoliage)
				? pixels.grid().collision()
				: null;
		}
		return isFoliage(state) ? Shapes.block() : null;
	}

	private static boolean isOnlyFoliage(PixelGrid grid) {
		return grid.count() > 0 && !grid.hasBuildings() && grid.counts().keySet().stream().allMatch(Foliage::isFoliage);
	}

	public static boolean isInside(LivingEntity entity) {
		return shape(entity.level(), entity.blockPosition(), entity.getInBlockState()) != null;
	}

	/** How someone hanging in foliage moves on, given how they would move on a ladder. */
	public static Vec3 hang(LivingEntity entity, Vec3 movement) {
		if (entity.isShiftKeyDown()) {
			double scale = TinySize.scaleOf(entity);
			// About as fast as climbing up.
			return new Vec3(movement.x, -0.15 * scale * (2.0 - scale), movement.z);
		}
		return entity.onGround() ? movement : new Vec3(movement.x, Math.max(movement.y, 0.0), movement.z);
	}
}
