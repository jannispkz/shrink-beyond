package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.ShulkerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.ShulkerBoxRenderer;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.ShellCut;

@Mixin(ShulkerBoxRenderer.class)
abstract class ShellsShulkerRendererMixin {
	private static final String DRAW = "render(Lnet/minecraft/world/level/block/entity/ShulkerBoxBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V";

	@Inject(method = DRAW, at = @At("HEAD"))
	private void shrinkbeyond$begin(ShulkerBoxBlockEntity entity, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay, CallbackInfo info) {
		ShellCut.begin(entity, pose);
	}

	@Inject(method = DRAW, at = @At("RETURN"))
	private void shrinkbeyond$end(ShulkerBoxBlockEntity entity, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay, CallbackInfo info) {
		ShellCut.end();
	}

	/** A raised lid is not where its holes are, so it stays whole. */
	@Redirect(
		method = DRAW,
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/ShulkerModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V")
	)
	private void shrinkbeyond$holes(ShulkerModel<?> model, PoseStack pose, VertexConsumer out, int light, int overlay) {
		if (!ShellCut.isActive()) {
			model.renderToBuffer(pose, out, light, overlay);
			return;
		}
		boolean raised = model.getLid().yRot != 0.0F;
		for (ModelPart part : model.parts()) {
			part.render(pose, raised && part == model.getLid() ? out : ShellCut.cut(out), light, overlay);
		}
	}
}
