package shrinkbeyond.size;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import shrinkbeyond.interact.Fixtures;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.pixel.PixelBlock;

/**
 * Lets tiny players look through grass and flowers. They stand inside those plants, so otherwise the plant would be
 * the only thing they could ever point at. Holes only tiny players fit through can be looked through as well.
 */
public class TinyClipContext extends ClipContext {
	public TinyClipContext(Vec3 from, Vec3 to, ClipContext.Block block, ClipContext.Fluid fluid, Entity entity) {
		super(from, to, block, fluid, entity);
	}

	@Override
	public VoxelShape getBlockShape(BlockState state, BlockGetter level, BlockPos pos) {
		// Pointed at pixel by pixel, even the ones that are walked through, like rails.
		if (Fixtures.is(state)) {
			return Fixtures.pixels(level, pos, state).collision();
		}
		VoxelShape holes = TinyShapes.of(state, level, pos);
		if (holes != null) {
			return holes;
		}
		// Little torches and flowers are walked through as well, but those are things to point at.
		return state.getCollisionShape(level, pos).isEmpty() && !state.is(Blocks.BROWN_MUSHROOM) && !(state.getBlock() instanceof PixelBlock)
			? Shapes.empty()
			: super.getBlockShape(state, level, pos);
	}
}
