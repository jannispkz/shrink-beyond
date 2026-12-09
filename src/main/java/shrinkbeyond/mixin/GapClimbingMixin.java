package shrinkbeyond.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.interact.Climbing;
import shrinkbeyond.interact.Foliage;
import shrinkbeyond.size.TinySize;

@Mixin(LivingEntity.class)
abstract class GapClimbingMixin {
	@Inject(method = "onClimbable", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$climbMore(CallbackInfoReturnable<Boolean> info) {
		if (!info.getReturnValueZ() && Climbing.canClimb((LivingEntity) (Object) this)) {
			info.setReturnValue(true);
		}
	}

	@Inject(method = "handleOnClimbable", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$hangInFoliage(Vec3 movement, CallbackInfoReturnable<Vec3> info) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (TinySize.isTiny(self) && self.onClimbable() && Foliage.isInside(self)) {
			info.setReturnValue(Foliage.hang(self, info.getReturnValue()));
		}
	}
}
