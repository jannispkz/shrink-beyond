package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.client.NearPlane;
import shrinkbeyond.size.TinySize;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@Shadow
	protected abstract void bobView(PoseStack pose, float partialTick);

	/** The head of someone tiny only moves up and down a tiny bit. */
	@Redirect(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;bobView(Lcom/mojang/blaze3d/vertex/PoseStack;F)V"))
	private void shrinkbeyond$bobLess(GameRenderer renderer, PoseStack pose, float partialTick) {
		float scale = (float) TinySize.scaleOf(Minecraft.getInstance().getCameraEntity());
		pose.scale(scale, scale, scale);
		this.bobView(pose, partialTick);
		pose.scale(1.0F / scale, 1.0F / scale, 1.0F / scale);
	}

	/** Normally anything closer than 5 cm is not drawn. */
	@ModifyConstant(method = "getProjectionMatrix", constant = @Constant(floatValue = 0.05F))
	private float shrinkbeyond$seeUpClose(float nearest, double fov) {
		return NearPlane.find(nearest, fov);
	}
}
