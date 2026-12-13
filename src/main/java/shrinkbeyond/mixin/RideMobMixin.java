package shrinkbeyond.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.wild.Rides;

@Mixin(Mob.class)
abstract class RideMobMixin {
	@Inject(method = "getControllingPassenger", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$letTinyOnesSteer(CallbackInfoReturnable<LivingEntity> info) {
		Player rider = Rides.rider((Mob) (Object) this);
		if (rider != null) {
			info.setReturnValue(rider);
		}
	}

	/** With someone on its back it has no plans of its own. A bee would even take them into its hive. */
	@Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$listenToTheRider(CallbackInfo info) {
		if (Rides.rider((Mob) (Object) this) != null) {
			info.cancel();
		}
	}
}
