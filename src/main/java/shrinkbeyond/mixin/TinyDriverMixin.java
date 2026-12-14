package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import net.minecraft.world.entity.animal.nautilus.AbstractNautilus;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.monster.Strider;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.interact.Riding;

/** Everything a player can steer. Camels and the other horses are horses. */
@Mixin({AbstractBoat.class, AbstractHorse.class, AbstractNautilus.class, HappyGhast.class, Pig.class, Strider.class})
abstract class TinyDriverMixin {
	@Inject(method = "getControllingPassenger", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$tooSmallToSteer(CallbackInfoReturnable<LivingEntity> info) {
		info.setReturnValue(Riding.driver((Entity) (Object) this, info.getReturnValue()));
	}
}
