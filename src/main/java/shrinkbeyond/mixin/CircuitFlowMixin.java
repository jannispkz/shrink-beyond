package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.circuit.SurfaceBlock;

@Mixin(FlowingFluid.class)
abstract class CircuitFlowMixin {
	@Inject(method = "tick", at = @At("HEAD"))
	private void shrinkbeyond$feelHeat(ServerLevel level, BlockPos pos, BlockState state, FluidState fluid, CallbackInfo info) {
		Circuits.feelHeat(level, pos);
	}

	@Inject(method = "spread", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$stayBelowTheSurface(ServerLevel level, BlockPos pos, BlockState state, FluidState fluid, CallbackInfo info) {
		if (level.getBlockState(pos).getBlock() instanceof SurfaceBlock) {
			info.cancel();
		}
	}

	/** The room above the surface counts as wet, but gives nothing to little water beside it. */
	@Inject(method = "canPassThroughWall", at = @At("HEAD"), cancellable = true)
	private static void shrinkbeyond$notFromAboveTheSurface(
		Direction direction, BlockGetter level, BlockPos pos, BlockState state, BlockPos next, BlockState other, CallbackInfoReturnable<Boolean> info
	) {
		if (direction != Direction.DOWN && other.getBlock() instanceof SurfaceBlock) {
			info.setReturnValue(false);
		}
	}
}
