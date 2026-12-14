package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.circuit.Hidden;

/** Fire only burns near players, and nobody is ever in the hidden world. What counts is who is near the real place. */
@Mixin(ServerLevel.class)
abstract class CircuitSpreadMixin {
	@Inject(method = "canSpreadFireAround", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$nearTheRealPlace(BlockPos pos, CallbackInfoReturnable<Boolean> info) {
		if (Circuits.isHidden((ServerLevel) (Object) this)) {
			Hidden.Place place = Hidden.real(Vec3.atCenterOf(pos));
			info.setReturnValue(place != null && place.level().canSpreadFireAround(BlockPos.containing(place.at())));
		}
	}
}
