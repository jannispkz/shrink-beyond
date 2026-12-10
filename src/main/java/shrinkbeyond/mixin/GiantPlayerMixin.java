package shrinkbeyond.mixin;

import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.giant.GiantSize;

/** A river only gets a giant's feet wet, and a jump does not slow them down. */
@Mixin(Player.class)
abstract class GiantPlayerMixin {
	@Inject(method = "isPushedByFluid()Z", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$standFirm(CallbackInfoReturnable<Boolean> pushed) {
		if (GiantSize.isGiant((Player) (Object) this)) {
			pushed.setReturnValue(false);
		}
	}

	/** Steering in the air has to be as much faster as walking is, or every jump would nearly bring a giant to a stop. */
	@Inject(method = "getFlyingSpeed()F", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$keepPace(CallbackInfoReturnable<Float> speed) {
		Player player = (Player) (Object) this;
		if (!player.getAbilities().flying) {
			speed.setReturnValue((float) (speed.getReturnValue() * GiantSize.pace(player)));
		}
	}
}
