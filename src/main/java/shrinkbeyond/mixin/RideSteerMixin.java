package shrinkbeyond.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.wild.Rides;

/** The parts of riding that the game leaves to each animal, for the ones that carry tiny players. */
@Mixin(LivingEntity.class)
abstract class RideSteerMixin {
	@Inject(method = "getRiddenInput", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$followTheKeys(Player rider, Vec3 input, CallbackInfoReturnable<Vec3> info) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (Rides.rider(self) == rider) {
			info.setReturnValue(Rides.input(self, rider));
		}
	}

	@Inject(method = "tickRidden", at = @At("HEAD"))
	private void shrinkbeyond$steer(Player rider, Vec3 input, CallbackInfo info) {
		if ((Object) this instanceof Mob self && Rides.rider(self) == rider) {
			Rides.steer(self, rider);
		}
	}

	@Inject(method = "getRiddenSpeed", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$setThePace(Player rider, CallbackInfoReturnable<Float> info) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (Rides.rider(self) == rider) {
			info.setReturnValue(Rides.speed(self));
		}
	}
}
