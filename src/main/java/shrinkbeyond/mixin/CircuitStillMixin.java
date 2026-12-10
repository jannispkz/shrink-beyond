package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.circuit.Circuits;

/** Little drops of water stay where they are put. */
@Mixin(FlowingFluid.class)
abstract class CircuitStillMixin {
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$stayPut(Level level, BlockPos pos, FluidState state, CallbackInfo info) {
		if (Circuits.isHidden(level)) {
			info.cancel();
		}
	}
}
