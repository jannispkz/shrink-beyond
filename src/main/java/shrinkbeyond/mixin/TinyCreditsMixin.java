package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.interact.ShoulderTravel;

/** The first way home from the End is not an ordinary trip between worlds. */
@Mixin(ServerPlayer.class)
abstract class TinyCreditsMixin {
	@Inject(method = "showEndCredits", at = @At("HEAD"))
	private void shrinkbeyond$bringTheRider(CallbackInfo info) {
		ShoulderTravel.setOff((ServerPlayer) (Object) this);
	}
}
