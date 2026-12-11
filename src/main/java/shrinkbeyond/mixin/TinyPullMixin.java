package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.interact.Blasts;

@Mixin(FishingHook.class)
abstract class TinyPullMixin {
	/** A normal rod reels in someone tiny as if they weighed as much as anyone. */
	@Redirect(method = "pullEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
	private void shrinkbeyond$reelInGently(Entity pulled, Vec3 after) {
		pulled.setDeltaMovement(Blasts.limit(pulled, pulled.getDeltaMovement(), after));
	}
}
