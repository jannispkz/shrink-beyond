package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.CampfireRenderer;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyItem;

@Mixin(CampfireRenderer.class)
abstract class CampfireRendererMixin {
	/** Tiny food is drawn small already. This makes it as small as a tiny one lying around, and puts it down on the log. */
	@Redirect(
		method = "render(Lnet/minecraft/world/level/block/entity/CampfireBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;renderStatic(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;IILcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;I)V"
		)
	)
	private void shrinkbeyond$layTinyFood(
		ItemRenderer renderer, ItemStack food, ItemDisplayContext context, int light, int overlay, PoseStack pose, MultiBufferSource buffers, Level level, int seed
	) {
		if (TinyItem.isTiny(food)) {
			pose.translate(0.0F, 0.0F, 0.0286F);
			pose.scale(1.0F / 3, 1.0F / 3, 1.0F / 3);
		}
		renderer.renderStatic(food, context, light, overlay, pose, buffers, level, seed);
	}
}
