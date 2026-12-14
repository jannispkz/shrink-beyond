package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.DepthEffects;

@Mixin(LightmapRenderStateExtractor.class)
abstract class LightmapMixin {
	@Inject(method = "extract", at = @At("RETURN"))
	private void shrinkbeyond$changeLight(LightmapRenderState light, float partialTick, CallbackInfo info) {
		if (light.needsUpdate) {
			DepthEffects.light(light, partialTick);
		}
	}
}
