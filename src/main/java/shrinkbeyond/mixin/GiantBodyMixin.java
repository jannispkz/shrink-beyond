package shrinkbeyond.mixin;

import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.giant.GiantSize;

/** The biggest giants look their size, but only their middle bumps into the world. */
@Mixin(LivingEntity.class)
abstract class GiantBodyMixin {
	@Inject(method = "getDimensions", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$bumpWithTheMiddle(Pose pose, CallbackInfoReturnable<EntityDimensions> dimensions) {
		EntityDimensions body = GiantSize.body((LivingEntity) (Object) this, dimensions.getReturnValue());
		if (body != null) {
			dimensions.setReturnValue(body);
		}
	}

}
