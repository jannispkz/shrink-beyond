package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.CampfireRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.client.TinyItemLook;

@Mixin(CampfireRenderer.class)
abstract class CampfireRendererMixin {
	@Redirect(
		method = "submit(Lnet/minecraft/client/renderer/blockentity/state/CampfireRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"
		)
	)
	private void shrinkbeyond$layTinyFood(ItemStackRenderState food, PoseStack pose, SubmitNodeCollector drawing, int light, int overlay, int outline) {
		if (((TinyItemLook.Sized) food).shrinkbeyond$isTiny()) {
			TinyItemLook.layOnFire(pose);
		}
		food.submit(pose, drawing, light, overlay, outline);
	}
}
