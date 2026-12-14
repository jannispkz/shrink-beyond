package shrinkbeyond.circuit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Only in the hidden world. It stands where big lava is next to tiny things: it runs into little holes and never runs
 * out, and a drop of water does not change it. The water is what turns to rock.
 */
public class BigLavaBlock extends Block implements LiquidBlockContainer {
	public BigLavaBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected FluidState getFluidState(BlockState state) {
		return Fluids.LAVA.defaultFluidState();
	}

	@Override
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, @Nullable Orientation from, boolean moved) {
		Circuits.flow(level, pos);
		for (Direction direction : Direction.values()) {
			// Water under it is what it falls onto, which the lava itself sees to.
			if (direction == Direction.DOWN) {
				continue;
			}
			BlockPos next = pos.relative(direction);
			BlockState there = level.getBlockState(next);
			if (there.getBlock() instanceof LiquidBlock && there.getFluidState().is(FluidTags.WATER) && !Circuits.isFixed(level, next)) {
				level.setBlockAndUpdate(next, Blocks.OBSIDIAN.defaultBlockState());
			}
		}
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return Shapes.empty();
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.INVISIBLE;
	}

	@Override
	public boolean canPlaceLiquid(@Nullable LivingEntity user, BlockGetter level, BlockPos pos, BlockState state, FluidState fluid) {
		return false;
	}

	@Override
	public boolean placeLiquid(LevelAccessor level, BlockPos pos, BlockState state, FluidState fluid) {
		return false;
	}
}
