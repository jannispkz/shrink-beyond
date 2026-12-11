package shrinkbeyond.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.giant.GiantSize;

/** A drift of powder snow is far too little to freeze a giant. */
@Mixin(LivingEntity.class)
abstract class GiantTrapFreezeMixin {
	@Inject(method = "canFreeze", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$stayWarm(CallbackInfoReturnable<Boolean> info) {
		if (GiantSize.isGiant((LivingEntity) (Object) this)) {
			info.setReturnValue(false);
		}
	}
}
