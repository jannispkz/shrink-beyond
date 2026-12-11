package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.giant.GiantLooks;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.size.TinyNameTag;
import shrinkbeyond.size.TinySize;

/** Around the whole of a player's name, so that a score under it moves along. Giants' names are seen to here too. */
@Mixin(PlayerRenderer.class)
abstract class TinyNameTagMixin {
	private static final String DRAW = "renderNameTag(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/network/chat/Component;"
		+ "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IF)V";

	@Inject(method = DRAW, at = @At("HEAD"))
	private void shrinkbeyond$sitOnTinyHeads(
		AbstractClientPlayer player, Component name, PoseStack pose, MultiBufferSource buffers, int light, float partialTick, CallbackInfo info
	) {
		pose.pushPose();
		Vec3 head = player.getAttachments().getNullable(EntityAttachment.NAME_TAG, 0, player.getViewYRot(partialTick));
		boolean giant = GiantSize.isGiant(player);
		if (head == null || !giant && !TinySize.isTiny(player)) {
			return;
		}
		Entity reader = Minecraft.getInstance().getCameraEntity();
		double wearer = giant ? GiantSize.scaleOf(player) : TinySize.scaleOf(player);
		double letters = giant ? GiantLooks.letters(wearer, reader == null ? 1.0 : GiantSize.scaleOf(reader))
			: reader == null ? 1.0 : TinySize.scaleOf(reader);
		pose.translate(0.0, TinyNameTag.height(head.y, wearer, letters), 0.0);
		pose.scale((float) letters, (float) letters, (float) letters);
		// The game moves up this far itself.
		pose.translate(0.0, -(head.y + TinyNameTag.ABOVE_HEAD), 0.0);
	}

	@Inject(method = DRAW, at = @At("RETURN"))
	private void shrinkbeyond$leaveTheRest(
		AbstractClientPlayer player, Component name, PoseStack pose, MultiBufferSource buffers, int light, float partialTick, CallbackInfo info
	) {
		pose.popPose();
	}
}
