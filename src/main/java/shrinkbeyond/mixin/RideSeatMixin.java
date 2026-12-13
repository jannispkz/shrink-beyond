package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.wild.Rides;

@Mixin(Entity.class)
abstract class RideSeatMixin {
	/** The game seats riders on top of everything, which is above the head of most of these. */
	@Inject(method = "getPassengerAttachmentPoint", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$sitOnTheBack(Entity rider, EntityDimensions size, float scale, CallbackInfoReturnable<Vec3> info) {
		Vec3 seat = Rides.seat((Entity) (Object) this, rider);
		if (seat != null) {
			info.setReturnValue(seat);
		}
	}
}
