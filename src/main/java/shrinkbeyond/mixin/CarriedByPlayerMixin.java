package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.car.ToyCar;

@Mixin(Entity.class)
abstract class CarriedByPlayerMixin {
	/** The game lets nobody ride what is not saved with the world, and players are not. Who sits on a shoulder is let down before anybody is saved. */
	@Redirect(
		method = "startRiding(Lnet/minecraft/world/entity/Entity;ZZ)Z",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/EntityType;canSerialize()Z")
	)
	private boolean shrinkbeyond$rideShoulders(EntityType<?> type, Entity ridden) {
		return type.canSerialize() || ridden instanceof Player && ((Object) this instanceof Player || (Object) this instanceof ToyCar);
	}
}
