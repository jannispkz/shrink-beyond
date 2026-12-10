package shrinkbeyond.mixin;

import java.util.OptionalLong;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.giant.SkyBodies;

/** While someone has taken the sun, it stays as dark as at midnight. */
@Mixin(DimensionType.class)
abstract class DaylightMixin {
	@Shadow
	@Final
	private OptionalLong fixedTime;

	@Inject(method = "timeOfDay", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$night(long dayTime, CallbackInfoReturnable<Float> timeOfDay) {
		if (this.fixedTime.isEmpty() && SkyBodies.isGone(true)) {
			timeOfDay.setReturnValue(0.5F);
		}
	}
}
