package shrinkbeyond.mixin;

import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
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

	/** All of them can be seen, not only the part that bumps into things. */
	@Inject(method = "getBoundingBoxForCulling", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$seeAllOfThem(CallbackInfoReturnable<AABB> box) {
		LivingEntity entity = (LivingEntity) (Object) this;
		if (GiantSize.isColossal(entity)) {
			double scale = GiantSize.scaleOf(entity);
			box.setReturnValue(new AABB(entity.position(), entity.position()).inflate(scale * 0.6, 0.0, scale * 0.6).expandTowards(0.0, scale * 2.0, 0.0));
		}
	}
}
