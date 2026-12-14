package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.PotentSulfurBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.size.TinySize;

/** A geyser lifts everyone as far as their size lets it, as a column of bubbles does. It does nothing to a giant. */
@Mixin(PotentSulfurBlockEntity.class)
abstract class GeyserMixin {
	/** How fast someone goes already, which the game only asks to see whether they are fast enough. */
	@Redirect(method = "lambda$static$5", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getDeltaMovement()Lnet/minecraft/world/phys/Vec3;"))
	private static Vec3 shrinkbeyond$feelFaster(Entity entity) {
		return GiantSize.isGiant(entity) ? new Vec3(0.0, Double.MAX_VALUE, 0.0) : entity.getDeltaMovement().scale(1.0 / TinySize.scaleOf(entity));
	}

	@Redirect(method = "lambda$static$5", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;addDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
	private static void shrinkbeyond$liftGently(Entity entity, Vec3 push) {
		entity.addDeltaMovement(push.scale(TinySize.scaleOf(entity)));
	}
}
