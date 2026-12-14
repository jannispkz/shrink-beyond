package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.Drawn;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** A tiny item bobs and spins like any other, all of it made small. */
@Mixin(ItemEntityRenderer.class)
abstract class ItemEntityRendererMixin {
	private static final String DRAW = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;"
		+ "Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V";

	@Inject(method = DRAW, at = @At("HEAD"))
	private void shrinkbeyond$shrink(ItemEntityRenderState state, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera, CallbackInfo info) {
		pose.pushPose();
		if (Drawn.of(state) instanceof ItemEntity item && TinyItem.isTiny(item.getItem())) {
			float scale = (float) TinySize.TINY_SCALE;
			pose.scale(scale, scale, scale);
		}
	}

	@Inject(method = DRAW, at = @At("RETURN"))
	private void shrinkbeyond$restore(ItemEntityRenderState state, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera, CallbackInfo info) {
		pose.popPose();
	}
}
