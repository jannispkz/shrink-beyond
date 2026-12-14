package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.DecoratedPotRenderer;
import net.minecraft.client.renderer.blockentity.state.DecoratedPotRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.UvMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.ShellCut;

@Mixin(DecoratedPotRenderer.class)
abstract class ShellsPotRendererMixin {
	private static final String DRAW = "submit(Lnet/minecraft/client/renderer/blockentity/state/DecoratedPotRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V";

	@Inject(method = DRAW, at = @At("HEAD"))
	private void shrinkbeyond$begin(DecoratedPotRenderState state, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera, CallbackInfo info) {
		ShellCut.begin(state, pose);
	}

	@Inject(method = DRAW, at = @At("RETURN"))
	private void shrinkbeyond$end(DecoratedPotRenderState state, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera, CallbackInfo info) {
		ShellCut.end();
	}

	@Redirect(
		method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IILnet/minecraft/world/level/block/entity/PotDecorations;I)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModelPart(Lnet/minecraft/client/model/geom/ModelPart;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IILnet/minecraft/client/renderer/texture/UvMapping;II)V"
		)
	)
	private void shrinkbeyond$holes(
		SubmitNodeCollector drawing, ModelPart part, PoseStack pose, RenderType type, int light, int overlay, UvMapping texture, int tint, int outline
	) {
		drawing.submitModelPart(part, pose, type, light, overlay, ShellCut.cut(texture), tint, outline);
	}
}
