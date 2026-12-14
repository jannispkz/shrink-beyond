package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.car.ToyCar;
import shrinkbeyond.interact.Bounces;
import shrinkbeyond.interact.Carrying;
import shrinkbeyond.size.TinySize;

@Mixin(LivingEntity.class)
abstract class TinyBodyLivingMixin {
	@Shadow
	protected boolean jumping;

	@Shadow
	protected abstract float getJumpPower();

	@Inject(method = "dismountVehicle", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$climbDown(Entity vehicle, CallbackInfo info) {
		if ((Object) this instanceof ServerPlayer rider && vehicle instanceof Player carrier) {
			Carrying.climbDown(rider, vehicle, carrier);
			info.cancel();
		} else if ((Object) this instanceof ServerPlayer rider && vehicle instanceof ToyCar car && car.getVehicle() instanceof Player carrier) {
			Carrying.climbDown(rider, vehicle, carrier);
			info.cancel();
		} else if ((Object) this instanceof ToyCar car && vehicle instanceof Player carrier && !car.level().isClientSide()) {
			Carrying.setDown(car, carrier);
			info.cancel();
		}
	}

	/** Holding the jump button would otherwise swap a big bounce for a small jump. */
	@Inject(method = "jumpFromGround", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$keepBouncing(CallbackInfo info) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (TinySize.isTiny(self) && self.getDeltaMovement().y > this.getJumpPower()) {
			info.cancel();
		}
	}

	@Inject(method = "travel", at = @At("TAIL"))
	private void shrinkbeyond$climbHoney(Vec3 input, CallbackInfo info) {
		if ((Object) this instanceof Player player) {
			Bounces.climbHoney(player, player.horizontalCollision || this.jumping);
		}
	}
}
