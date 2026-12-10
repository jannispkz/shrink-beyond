package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.RisingSun;
import shrinkbeyond.giant.SkyBodies;

/**
 * A night without the moon, or without the sun that lights it, is far darker. Only what a torch or a lamp lights is easy
 * to make out. While the sun is on its way back up, it lights everything around.
 */
@Mixin(LightTexture.class)
abstract class MoonlessNightMixin {
	/** How much of the light of the night sky is the moon's. */
	private static final float MOONLIGHT = 0.78F;

	@Shadow
	@Final
	private NativeImage lightPixels;

	@Inject(method = "updateLightTexture", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/DynamicTexture;upload()V"))
	private void shrinkbeyond$noMoonlight(float partialTick, CallbackInfo info) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null || !SkyBodies.hasSky(level)) {
			return;
		}
		float glare = RisingSun.glare(partialTick);
		if (SkyBodies.isGone(true) || SkyBodies.isGone(false)) {
			this.shrinkbeyond$darken(level, partialTick);
		}
		if (glare > 0.0F) {
			for (int sky = 0; sky < 16; sky++) {
				for (int block = 0; block < 16; block++) {
					// Open air gets the most of it, deep caves hardly any.
					float lit = 0.9F * glare * Math.min(1.0F, sky / 8.0F);
					int colour = this.lightPixels.getPixelRGBA(block, sky);
					int red = (int) Mth.lerp(lit, colour & 255, 255);
					int green = (int) Mth.lerp(lit, colour >> 8 & 255, 250);
					int blue = (int) Mth.lerp(lit, colour >> 16 & 255, 230);
					this.lightPixels.setPixelRGBA(block, sky, 0xFF000000 | blue << 16 | green << 8 | red);
				}
			}
		}
	}

	@Unique
	private void shrinkbeyond$darken(ClientLevel level, float partialTick) {
		// How much it is night, the same way the game works it out. Without the sun it always is.
		float night = Mth.clamp(1.0F - (Mth.cos(level.getTimeOfDay(partialTick) * Mth.TWO_PI) * 2.0F + 0.2F), 0.0F, 1.0F);
		for (int sky = 1; sky < 16; sky++) {
			for (int block = 0; block < 16; block++) {
				// Caves stay as they are, and so does what has a light of its own near it.
				float keep = 1.0F - MOONLIGHT * night * Math.min(1.0F, sky / 8.0F) * (1.0F - block / 15.0F);
				int colour = this.lightPixels.getPixelRGBA(block, sky);
				int red = (int) ((colour & 255) * keep);
				int green = (int) ((colour >> 8 & 255) * keep);
				int blue = (int) ((colour >> 16 & 255) * keep);
				this.lightPixels.setPixelRGBA(block, sky, 0xFF000000 | blue << 16 | green << 8 | red);
			}
		}
	}
}
