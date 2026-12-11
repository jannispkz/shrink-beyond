package shrinkbeyond.mixin;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gameevent.vibrations.VibrationSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.size.TinySize;

/**
 * What listens for vibrations, which is sculk and the Warden, does not hear someone tiny walk, swim or land. Standing
 * on a sensor still sets it off.
 */
@Mixin(VibrationSystem.User.class)
public interface TinyFootfallMixin {
	@Inject(method = "isValidVibration", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$tooLightToHear(Holder<GameEvent> event, GameEvent.Context context, CallbackInfoReturnable<Boolean> info) {
		Entity source = context.sourceEntity();
		if (source != null && TinySize.scaleOf(source) < 1.0
			&& (event.equals(GameEvent.STEP) || event.equals(GameEvent.SWIM) || event.equals(GameEvent.HIT_GROUND))) {
			info.setReturnValue(false);
		}
	}
}
