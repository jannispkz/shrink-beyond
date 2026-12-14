package shrinkbeyond.circuit;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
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
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Only in the hidden world. It is the room between the surface of big water or lava and the top of its block. Nothing runs
 * in or out there, but plants beside it still find water, as they do next to the lowest stream, and what falls on it meets
 * what is below. See also {@link shrinkbeyond.mixin.CircuitFlowMixin}.
 */
public class SurfaceBlock extends Block implements LiquidBlockContainer {
	/** Whether there is lava below, and not water. */
	public static final BooleanProperty LAVA = BooleanProperty.create("lava");

	public SurfaceBlock(Properties properties) {
		super(properties);
		this.registerDefaultState(this.stateDefinition.any().setValue(LAVA, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(LAVA);
	}

	@Override
	protected FluidState getFluidState(BlockState state) {
		return (state.getValue(LAVA) ? Fluids.LAVA : Fluids.WATER).defaultFluidState();
	}

	@Override
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, @Nullable Orientation from, boolean moved) {
		if (!this.isMet(state, level, pos)) {
			return;
		}
		if (state.getValue(LAVA)) {
			level.setBlockAndUpdate(pos.above(), Blocks.OBSIDIAN.defaultBlockState());
		} else {
			// Lava takes as long to fall in as it takes to flow.
			Circuits.feelHeat(level, pos);
			level.scheduleTick(pos, this, Fluids.LAVA.getTickDelay(level));
		}
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (!state.getValue(LAVA) && this.isMet(state, level, pos)) {
			level.setBlockAndUpdate(pos.above(), Blocks.STONE.defaultBlockState());
		}
	}

	/** Whether there is little lava on big water, or little water on big lava. */
	private boolean isMet(BlockState state, Level level, BlockPos pos) {
		BlockState above = level.getBlockState(pos.above());
		return above.getBlock() instanceof LiquidBlock && above.getFluidState().is(state.getValue(LAVA) ? FluidTags.WATER : FluidTags.LAVA)
			&& !Circuits.isFixed(level, pos.above());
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
