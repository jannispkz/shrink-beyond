package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.MinecartBehavior;
import net.minecraft.world.entity.vehicle.minecart.NewMinecartBehavior;
import net.minecraft.world.entity.vehicle.minecart.OldMinecartBehavior;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.interact.Riding;

/** Someone tiny in a cart is too light to push it along the rails like a big rider. */
@Mixin({OldMinecartBehavior.class, NewMinecartBehavior.class})
abstract class TinyCartTrackMixin extends MinecartBehavior {
	private TinyCartTrackMixin(AbstractMinecart minecart) {
		super(minecart);
	}

	@Redirect(
		method = {"moveAlongTrack", "calculatePlayerInputSpeed"},
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/minecart/AbstractMinecart;getFirstPassenger()Lnet/minecraft/world/entity/Entity;")
	)
	private Entity shrinkbeyond$tooLightToDrive(AbstractMinecart cart) {
		return Riding.pusher(cart);
	}
}
