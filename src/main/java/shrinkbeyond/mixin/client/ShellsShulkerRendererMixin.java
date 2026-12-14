package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Set;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.ShulkerBoxRenderer;
import net.minecraft.client.renderer.blockentity.state.ShulkerBoxRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.resources.model.sprite.SpriteGetter;
import net.minecraft.client.resources.model.sprite.SpriteId;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.ShellCut;

@Mixin(ShulkerBoxRenderer.class)
abstract class ShellsShulkerRendererMixin {
	private static final String DRAW = "submit(Lnet/minecraft/client/renderer/blockentity/state/ShulkerBoxRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V";

	@Inject(method = DRAW, at = @At("HEAD"))
	private void shrinkbeyond$begin(ShulkerBoxRenderState state, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera, CallbackInfo info) {
		ShellCut.begin(state, pose);
	}

	@Inject(method = DRAW, at = @At("RETURN"))
	private void shrinkbeyond$end(ShulkerBoxRenderState state, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera, CallbackInfo info) {
		ShellCut.end();
	}

	/** A raised lid is not where its holes are, so it stays whole. */
	@Redirect(
		method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IIFLnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;Lnet/minecraft/client/resources/model/sprite/SpriteId;I)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;IIILnet/minecraft/client/resources/model/sprite/SpriteId;Lnet/minecraft/client/resources/model/sprite/SpriteGetter;I)V"
		)
	)
	private <S> void shrinkbeyond$holes(
		SubmitNodeCollector drawing, Model<S> model, S open, PoseStack pose, int light, int overlay, int tint, SpriteId texture, SpriteGetter sprites, int outline
	) {
		if (!ShellCut.isActive()) {
			drawing.submitModel(model, open, pose, light, overlay, tint, texture, sprites, outline);
			return;
		}
		float lid = (Float) open;
		ShellCut.drawWithLid(drawing, (Model<Float>) model, lid, pose, light, overlay, texture, sprites, lid == 0.0F ? Set.of() : Set.of("lid"));
	}
}
