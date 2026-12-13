package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.sensing.Sensing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.wild.Hiding;

@Mixin(Sensing.class)
abstract class HidingSightMixin {
	@Redirect(method = "hasLineOfSight", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Mob;hasLineOfSight(Lnet/minecraft/world/entity/Entity;)Z"))
	private boolean shrinkbeyond$lookBetweenThePlants(Mob seeker, Entity target) {
		return !Hiding.isLost(seeker, target) && seeker.hasLineOfSight(target);
	}
}
