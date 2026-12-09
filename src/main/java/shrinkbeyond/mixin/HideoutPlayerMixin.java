package shrinkbeyond.mixin;

import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.interact.Hideout;

@Mixin(Player.class)
abstract class HideoutPlayerMixin {
	/** Someone who sneaked into a chest would be out again right away without this. */
	@Inject(method = "wantsToStopRiding", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$stayHidden(CallbackInfoReturnable<Boolean> info) {
		Player self = (Player) (Object) this;
		if (self.getVehicle() instanceof Hideout hideout) {
			info.setReturnValue(hideout.wantsOut(self));
		}
	}
}
