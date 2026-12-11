package shrinkbeyond.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.interact.PixelContact;
import shrinkbeyond.size.TinySize;

@Mixin(LivingEntity.class)
abstract class ContactLivingMixin {
	@Shadow
	protected boolean jumping;

	/** The game only climbs powder snow that fills the whole block someone is in. */
	@Inject(method = "handleRelativeFrictionAndCalculateMovement", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$climbSnow(Vec3 input, float friction, CallbackInfoReturnable<Vec3> info) {
		LivingEntity self = (LivingEntity) (Object) this;
		if ((self.horizontalCollision || this.jumping) && PixelContact.climbsSnow(self)) {
			double scale = TinySize.scaleOf(self);
			// As fast as the mod climbs everything else.
			info.setReturnValue(new Vec3(info.getReturnValue().x, 0.2 * scale * (2.0 - scale), info.getReturnValue().z));
		}
	}

	/** Tiny leather is not on the game's list of warm things. */
	@Inject(method = "canFreeze", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$tinyLeather(CallbackInfoReturnable<Boolean> info) {
		if (info.getReturnValueZ() && PixelContact.wearsWarmTinyClothes((LivingEntity) (Object) this)) {
			info.setReturnValue(false);
		}
	}
}
