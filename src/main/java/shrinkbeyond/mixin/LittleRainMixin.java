package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.pixel.LittleRain;
import shrinkbeyond.size.TinySize;

/** Rain reaches the tiny down in a dug block, so it puts them out and lets them use riptide. */
@Mixin(Entity.class)
abstract class LittleRainMixin {
	@Inject(method = "isInRain", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$rainOnPixels(CallbackInfoReturnable<Boolean> info) {
		Entity self = (Entity) (Object) this;
		if (!info.getReturnValueZ() && TinySize.fitsInTinyPlaces(self) && LittleRain.wets(self)) {
			info.setReturnValue(true);
		}
	}
}
