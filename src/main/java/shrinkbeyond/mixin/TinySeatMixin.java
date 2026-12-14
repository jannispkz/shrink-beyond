package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.interact.Riding;

/** Where someone tiny sits in a boat or a cart. */
@Mixin({AbstractBoat.class, AbstractMinecart.class})
abstract class TinySeatMixin {
	@Inject(method = "getPassengerAttachmentPoint", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$onTheEdge(Entity rider, EntityDimensions size, float scale, CallbackInfoReturnable<Vec3> info) {
		info.setReturnValue(Riding.seat((Entity) (Object) this, rider, info.getReturnValue()));
	}
}
