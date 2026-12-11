package shrinkbeyond.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import shrinkbeyond.giant.GiantSize;

/**
 * A giant on an elytra covers ground as much faster as they walk. Only the distance of each tick grows, so steering,
 * diving and rockets all feel as they always do.
 */
@Mixin(LivingEntity.class)
abstract class GiantGlideMixin {
	/** The third move in this method is the one for gliding, after the ones for water and lava. */
	@ModifyArg(
		method = "travel",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V", ordinal = 2)
	)
	private Vec3 shrinkbeyond$glideFurther(Vec3 movement) {
		return movement.scale(GiantSize.pace((LivingEntity) (Object) this));
	}
}
