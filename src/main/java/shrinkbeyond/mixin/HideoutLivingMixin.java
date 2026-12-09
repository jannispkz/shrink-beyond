package shrinkbeyond.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.interact.Hideouts;
import shrinkbeyond.interact.InnerLadder;

@Mixin(LivingEntity.class)
abstract class HideoutLivingMixin {
	/** Monsters do not look for anyone in a chest, and the ones already after them give up. */
	@Inject(method = "canBeSeenByAnyone", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$outOfSight(CallbackInfoReturnable<Boolean> info) {
		if (Hideouts.isHidden((LivingEntity) (Object) this)) {
			info.setReturnValue(false);
		}
	}

	/** The ladders inside cauldrons and such are not blocks, so the game does not know to climb them. */
	@Inject(method = "onClimbable", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$climbInnerLadders(CallbackInfoReturnable<Boolean> info) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (!info.getReturnValueZ() && !self.isSpectator() && InnerLadder.isClimbing(self)) {
			info.setReturnValue(true);
		}
	}
}
