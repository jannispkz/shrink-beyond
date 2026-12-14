package shrinkbeyond.mixin.client;

import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.Giants;
import shrinkbeyond.client.LittleRainView;
import shrinkbeyond.client.TravelView;

/** After the game's own rain and snow, the rest of the way down into dug and little blocks. */
@Mixin(WeatherEffectRenderer.class)
abstract class LittleRainViewMixin {
	@Shadow
	private WeatherEffectRenderer.ColumnInstance createRainColumnInstance(
		RandomSource random, long ticks, int x, int bottom, int top, int z, int light, float partialTick
	) {
		throw new AssertionError();
	}

	@Shadow
	private WeatherEffectRenderer.ColumnInstance createSnowColumnInstance(
		RandomSource random, long ticks, int x, int bottom, int top, int z, int light, float partialTick
	) {
		throw new AssertionError();
	}

	@Inject(method = "extractRenderState", at = @At("RETURN"))
	private void shrinkbeyond$rainIntoPixels(ClientLevel level, float partialTick, Vec3 camera, WeatherRenderState weather, CallbackInfo info) {
		// The rain of the new world would be in front of the old sky, and rain in a photo would stop in the air.
		if (TravelView.isSkyHidden() || Giants.isPhotographing()) {
			weather.reset();
		}
		LittleRainView.look(
			level, partialTick, camera, weather,
			(kind, random, ticks, x, bottom, top, z, light, partial) -> kind == Biome.Precipitation.RAIN
				? this.createRainColumnInstance(random, ticks, x, bottom, top, z, light, partial)
				: this.createSnowColumnInstance(random, ticks, x, bottom, top, z, light, partial)
		);
	}

	@Inject(method = "render", at = @At("RETURN"))
	private void shrinkbeyond$drawStrips(WeatherRenderState weather, RenderPass pass, OitStage stage, CallbackInfo info) {
		LittleRainView.draw(pass, stage);
	}
}
