package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.giant.GiantLooks;

/** The game stops showing a name a fixed way off. The name of a giant, and the score under it, show from further. */
@Mixin({EntityRenderer.class, LivingEntityRenderer.class, PlayerRenderer.class})
abstract class GiantNameRangeMixin {
	@Redirect(
		method = {
			"shouldShowName(Lnet/minecraft/world/entity/LivingEntity;)Z",
			"renderNameTag(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/network/chat/Component;"
				+ "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IF)V",
			"renderNameTag(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/network/chat/Component;"
				+ "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IF)V"
		},
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;distanceToSqr(Lnet/minecraft/world/entity/Entity;)D")
	)
	private double shrinkbeyond$readGiantsFromFar(EntityRenderDispatcher dispatcher, Entity entity) {
		return GiantLooks.asIfCloser(dispatcher.distanceToSqr(entity), entity);
	}
}
