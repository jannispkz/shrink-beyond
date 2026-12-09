package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.Giants;
import shrinkbeyond.client.TravelView;

@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	/** The clouds and the rain of the new world would be in front of the old sky. */
	@Inject(method = {"renderClouds", "renderSnowAndRain"}, at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$hideWeather(CallbackInfo info) {
		if (TravelView.isSkyHidden()) {
			info.cancel();
		}
	}

	/** Rain in a photo would stop in the air. */
	@Inject(method = "renderSnowAndRain", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$noFrozenRain(CallbackInfo info) {
		if (Giants.isPhotographing()) {
			info.cancel();
		}
	}
}
