package shrinkbeyond.mixin;

import net.minecraft.world.entity.WalkAnimationState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.giant.Pace;

/** Lets legs swing just as far but not as often. */
@Mixin(WalkAnimationState.class)
abstract class WalkAnimationStateMixin implements Pace {
	@Shadow
	private float speed;

	@Shadow
	private float position;

	@Shadow
	private float positionScale;

	@Unique
	private float shrinkbeyond$pace = 1.0F;

	@Override
	public void shrinkbeyond$setPace(float pace) {
		this.shrinkbeyond$pace = pace;
	}

	@Inject(method = "update", at = @At("TAIL"))
	private void shrinkbeyond$swingAtPace(float target, float factor, float scale, CallbackInfo info) {
		this.position -= this.speed * (1.0F - this.shrinkbeyond$pace);
	}

	@Inject(method = "position(F)F", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$betweenTicks(float partialTick, CallbackInfoReturnable<Float> info) {
		info.setReturnValue((this.position - this.speed * this.shrinkbeyond$pace * (1.0F - partialTick)) * this.positionScale);
	}
}
