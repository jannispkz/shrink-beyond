package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.interact.Blasts;

@Mixin(Explosion.class)
abstract class TinyBlastMixin {
	/** How much of the throw the one being thrown right now really got. */
	@Unique
	private Vec3 shrinkbeyond$got;

	@Redirect(method = "explode", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
	private void shrinkbeyond$throwNoFurtherThanAPiston(Entity entity, Vec3 after) {
		Vec3 before = entity.getDeltaMovement();
		Vec3 limited = Blasts.limit(entity, before, after);
		this.shrinkbeyond$got = limited == after ? null : limited.subtract(before);
		entity.setDeltaMovement(limited);
	}

	/** A player's own game is told how hard they were thrown, and moves them by that. */
	@ModifyArg(method = "explode", at = @At(value = "INVOKE", target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"), index = 1)
	private Object shrinkbeyond$tellThemTheSame(Object knockback) {
		return this.shrinkbeyond$got == null ? knockback : this.shrinkbeyond$got;
	}
}
