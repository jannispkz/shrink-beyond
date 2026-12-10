package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.giant.GiantSize;

@Mixin(Entity.class)
abstract class GiantEntityMixin {
	/** A giant with their head in a roof is not stuck in it. */
	@Inject(method = "isInWall", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$neverSuffocate(CallbackInfoReturnable<Boolean> inWall) {
		if (GiantSize.isGiant((Entity) (Object) this)) {
			inWall.setReturnValue(false);
		}
	}

	/** Giants jump straight out of water that others would have to swim up from. */
	@Inject(method = "getFluidJumpThreshold", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$jumpOutOfPuddles(CallbackInfoReturnable<Double> threshold) {
		Entity entity = (Entity) (Object) this;
		if (GiantSize.isGiant(entity)) {
			threshold.setReturnValue(GiantSize.wadingDepth(entity));
		}
	}
}
