package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.LittleRainView;

/** After the game's own rain and snow, the rest of the way down into dug and little blocks. */
@Mixin(LevelRenderer.class)
abstract class LittleRainViewMixin {
	@Shadow
	private int ticks;
	@Shadow
	@Final
	private float[] rainSizeX;
	@Shadow
	@Final
	private float[] rainSizeZ;

	@Inject(method = "renderSnowAndRain", at = @At("TAIL"))
	private void shrinkbeyond$rainIntoPixels(LightTexture light, float partialTick, double x, double y, double z, CallbackInfo info) {
		LittleRainView.draw(light, this.ticks, partialTick, x, y, z, this.rainSizeX, this.rainSizeZ);
	}
}
