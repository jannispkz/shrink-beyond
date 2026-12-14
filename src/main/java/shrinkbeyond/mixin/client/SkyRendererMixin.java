package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.GiantClient;
import shrinkbeyond.client.Skies;
import shrinkbeyond.client.SkyFog;
import shrinkbeyond.giant.SkyBodies;

@Mixin(SkyRenderer.class)
abstract class SkyRendererMixin {
	@Inject(method = "prepare", at = @At("HEAD"))
	private void shrinkbeyond$prepareOurs(SkyRenderState state, CallbackInfo info) {
		Skies.prepare();
	}

	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$drawOurs(SkyRenderState state, RenderPass pass, Vector4f fog, CallbackInfo info) {
		if (Skies.draw(pass)) {
			Skies.drawOver(pass);
			info.cancel();
			return;
		}
		GpuBufferSlice apart = shrinkbeyond$fog();
		if (apart != null) {
			pass.setUniform("Fog", apart);
		}
	}

	@Unique
	@Nullable
	private static GpuBufferSlice shrinkbeyond$fog() {
		return ((SkyFog) ((GameRendererAccessor) Minecraft.getInstance().gameRenderer).shrinkbeyond$fog()).shrinkbeyond$skyFog();
	}

	@Inject(method = "render", at = @At("RETURN"))
	private void shrinkbeyond$drawOver(SkyRenderState state, RenderPass pass, Vector4f fog, CallbackInfo info) {
		if (shrinkbeyond$fog() != null) {
			pass.setUniform("Fog", RenderSystem.getShaderFog());
		}
		Skies.drawOver(pass);
	}

	/** Draws the sun and the moon with no size at all while someone has them. */
	@ModifyConstant(method = "renderSun", constant = @Constant(floatValue = 30.0F))
	private float shrinkbeyond$noSun(float size) {
		return SkyBodies.isGone(true) ? 0.0F : size;
	}

	/** A moon without a sun to light it is dark too. */
	@ModifyConstant(method = "renderMoon", constant = @Constant(floatValue = 20.0F))
	private float shrinkbeyond$noMoon(float size) {
		return SkyBodies.isGone(false) || SkyBodies.isGone(true) ? 0.0F : size;
	}

	/** The biggest giants have their heads so far up that the sky above them is nearly black. */
	@Inject(method = "extractRenderState", at = @At("RETURN"))
	private void shrinkbeyond$thinAir(ClientLevel level, float partialTick, Camera camera, SkyRenderState state, CallbackInfo info) {
		float space = GiantClient.space();
		if (space > 0.0F) {
			state.skyColor = state.skyColor.mul(1.0F - 0.97F * space, new Vector3f());
		}
	}
}
