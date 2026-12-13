package shrinkbeyond.mixin;

import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.wild.Rides;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class RideFloatingMixin {
	/** The game throws out whoever is in the air on something for longer than a fall takes. Chickens take their time. */
	@Redirect(method = "handleMoveVehicle", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isNoGravity()Z"))
	private boolean shrinkbeyond$letChickensGlide(Entity vehicle) {
		return vehicle.isNoGravity() || Rides.rider(vehicle) != null;
	}
}
