package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.NameTags;

/** Around the whole of a player's name, so that a score under it is sized and moves along. */
@Mixin(PlayerRenderer.class)
abstract class PlayerNameTagSizeMixin {
	private static final String DRAW = "renderNameTag(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/network/chat/Component;"
		+ "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IF)V";

	@Inject(method = DRAW, at = @At("HEAD"))
	private void shrinkbeyond$fit(
		AbstractClientPlayer player, Component name, PoseStack pose, MultiBufferSource buffers, int light, float partialTick, CallbackInfo info
	) {
		pose.pushPose();
		NameTags.fit(player, pose, partialTick);
	}

	@Inject(method = DRAW, at = @At("RETURN"))
	private void shrinkbeyond$leaveTheRest(
		AbstractClientPlayer player, Component name, PoseStack pose, MultiBufferSource buffers, int light, float partialTick, CallbackInfo info
	) {
		pose.popPose();
	}
}
