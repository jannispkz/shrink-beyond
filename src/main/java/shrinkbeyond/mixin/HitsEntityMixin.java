package shrinkbeyond.mixin;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.play.Hits;

@Mixin(Entity.class)
abstract class HitsEntityMixin {
	/** Paintings, frames, armour stands, boats and minecarts all ask this before they take a blow. */
	@Inject(method = "isInvulnerableToBase", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$tooSmallToHarm(DamageSource source, CallbackInfoReturnable<Boolean> info) {
		if (Hits.shrugsOff((Entity) (Object) this, source)) {
			info.setReturnValue(true);
		}
	}
}
