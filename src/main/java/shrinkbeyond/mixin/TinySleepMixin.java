package shrinkbeyond.mixin;

import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class TinySleepMixin {
	/**
	 * The game has one size for everyone who sleeps. Next to a wall that does not fit into a little bed, and whoever does
	 * not fit gets up and crouches on it instead.
	 */
	@Inject(method = "getDimensions", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$lieDownSmall(Pose pose, CallbackInfoReturnable<EntityDimensions> info) {
		float scale = ((LivingEntity) (Object) this).getScale();
		if (pose == Pose.SLEEPING && scale < 1.0F) {
			EntityDimensions size = info.getReturnValue();
			info.setReturnValue(EntityDimensions.fixed(size.width() * scale, size.height() * scale).withEyeHeight(size.eyeHeight() * scale));
		}
	}
}
