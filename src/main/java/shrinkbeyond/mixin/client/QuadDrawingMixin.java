package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.feature.BlockModelFeatureRenderer;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.client.Look;

/** Items and blocks that are not part of the world keep the shadows and light their faces have of their own. */
@Mixin({ItemFeatureRenderer.class, BlockModelFeatureRenderer.class})
abstract class QuadDrawingMixin {
	@Redirect(
		method = {"prepareMainSubmit", "putQuad"},
		at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;putBakedQuad(Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lnet/minecraft/client/resources/model/geometry/BakedQuad;Lcom/mojang/blaze3d/vertex/QuadInstance;)V")
	)
	private static void shrinkbeyond$addOwnLook(VertexConsumer vertices, PoseStack.Pose pose, BakedQuad quad, QuadInstance corners) {
		vertices.putBakedQuad(pose, quad, Look.over(quad, corners));
	}
}
