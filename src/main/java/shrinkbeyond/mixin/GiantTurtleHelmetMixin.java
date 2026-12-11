package shrinkbeyond.mixin;

import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.giant.Company;

/** A helmet a giant wears is as big as they are, and so is the breath it holds. */
@Mixin(Player.class)
abstract class GiantTurtleHelmetMixin {
	@Inject(method = "turtleHelmetTick", at = @At("HEAD"))
	private void shrinkbeyond$wholeBreath(CallbackInfo info) {
		Company.giveInFull((Player) (Object) this, true);
	}

	@Inject(method = "turtleHelmetTick", at = @At("RETURN"))
	private void shrinkbeyond$breathDone(CallbackInfo info) {
		Company.giveInFull((Player) (Object) this, false);
	}
}
