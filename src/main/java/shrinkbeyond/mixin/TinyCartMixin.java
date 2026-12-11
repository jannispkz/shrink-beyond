package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.interact.Riding;

/** A normal cart is heavy. Little carts push their own way. */
@Mixin(AbstractMinecart.class)
abstract class TinyCartMixin {
	@Redirect(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;push(DDD)V"))
	private void shrinkbeyond$pushByWeight(AbstractMinecart cart, double x, double y, double z, Entity pusher) {
		double strength = Riding.weight(pusher);
		cart.push(x * strength, y, z * strength);
	}

	@Redirect(method = "moveAlongTrack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;getFirstPassenger()Lnet/minecraft/world/entity/Entity;"))
	private Entity shrinkbeyond$tooLightToDrive(AbstractMinecart cart) {
		return Riding.pusher(cart);
	}
}
