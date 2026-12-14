package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.Panorama;
import shrinkbeyond.size.TinySize;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@Shadow
	private void bobView(CameraRenderState camera, PoseStack pose) {
		throw new AssertionError();
	}

	/** The head of someone tiny only moves up and down a tiny bit. */
	@Redirect(
		method = "renderLevel",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/GameRenderer;bobView(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;)V"
		)
	)
	private void shrinkbeyond$bobLess(GameRenderer renderer, CameraRenderState camera, PoseStack pose) {
		float scale = (float) TinySize.scaleOf(Minecraft.getInstance().getCameraEntity());
		pose.scale(scale, scale, scale);
		this.bobView(camera, pose);
		pose.scale(1.0F / scale, 1.0F / scale, 1.0F / scale);
	}

	/** The six sides of a photo have to fit together. */
	@Inject(method = {"bobHurt", "bobView"}, at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$holdStill(CameraRenderState camera, PoseStack pose, CallbackInfo info) {
		if (Panorama.isPhotographing()) {
			info.cancel();
		}
	}
}
