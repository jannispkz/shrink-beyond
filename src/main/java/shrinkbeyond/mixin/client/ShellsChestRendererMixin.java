package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.ChestRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.ShellCut;

@Mixin(ChestRenderer.class)
abstract class ShellsChestRendererMixin {
	private static final String DRAW = "render(Lnet/minecraft/world/level/block/entity/BlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V";

	@Inject(method = DRAW, at = @At("HEAD"))
	private void shrinkbeyond$begin(BlockEntity entity, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay, CallbackInfo info) {
		ShellCut.begin(entity, pose);
	}

	@Inject(method = DRAW, at = @At("RETURN"))
	private void shrinkbeyond$end(BlockEntity entity, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay, CallbackInfo info) {
		ShellCut.end();
	}

	/** The game's own drawing, with the holes taken out. A raised lid is not where its holes are, so it stays whole. */
	@Inject(
		method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/client/model/geom/ModelPart;Lnet/minecraft/client/model/geom/ModelPart;Lnet/minecraft/client/model/geom/ModelPart;FII)V",
		at = @At("HEAD"),
		cancellable = true
	)
	private void shrinkbeyond$holes(PoseStack pose, VertexConsumer out, ModelPart lid, ModelPart lock, ModelPart bottom, float openness, int light, int overlay, CallbackInfo info) {
		if (!ShellCut.isActive()) {
			return;
		}
		lid.xRot = -(openness * (float) (Math.PI / 2));
		lock.xRot = lid.xRot;
		lid.render(pose, openness == 0.0F ? ShellCut.cut(out) : out, light, overlay);
		lock.render(pose, out, light, overlay);
		bottom.render(pose, ShellCut.cut(out), light, overlay);
		info.cancel();
	}
}
