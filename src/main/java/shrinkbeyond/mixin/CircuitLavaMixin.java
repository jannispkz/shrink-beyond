package shrinkbeyond.mixin;

import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.material.LavaFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.circuit.Circuits;

@Mixin(LavaFluid.class)
abstract class CircuitLavaMixin {
	// The hidden world is as cool as the Overworld, whatever world it stands for.

	@Inject(method = "getSlopeFindDistance", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$lookFurtherWhenHot(LevelReader level, CallbackInfoReturnable<Integer> info) {
		if (Circuits.isHot(level)) {
			info.setReturnValue(4);
		}
	}

	@Inject(method = "getDropOff", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$runFurtherWhenHot(LevelReader level, CallbackInfoReturnable<Integer> info) {
		if (Circuits.isHot(level)) {
			info.setReturnValue(1);
		}
	}

	@Inject(method = "getTickDelay", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$runFasterWhenHot(LevelReader level, CallbackInfoReturnable<Integer> info) {
		if (Circuits.isHot(level)) {
			info.setReturnValue(10);
		}
	}
}
