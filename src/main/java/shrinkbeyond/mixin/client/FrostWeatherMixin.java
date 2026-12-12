package shrinkbeyond.mixin.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.FrostWeather;
import shrinkbeyond.giant.SkyBodies;

/**
 * While everything is frozen, whatever falls from the sky is snow, everywhere in the overworld. Mods with seasons replace
 * the lines that ask for the weather, so this answers the question instead, in {@link FrostBiomeMixin}.
 */
@Mixin(LevelRenderer.class)
abstract class FrostWeatherMixin {
	@Shadow
	@Nullable
	private ClientLevel level;

	@Inject(method = {"renderSnowAndRain", "tickRain"}, at = @At("HEAD"))
	private void shrinkbeyond$startSnowing(CallbackInfo info) {
		FrostWeather.draw(this.level != null && SkyBodies.isSnowing(this.level));
	}

	@Inject(method = {"renderSnowAndRain", "tickRain"}, at = @At("RETURN"))
	private void shrinkbeyond$stopSnowing(CallbackInfo info) {
		FrostWeather.draw(false);
	}
}
