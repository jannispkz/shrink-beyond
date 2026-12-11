package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.NameTags;

/** The names of creatures, like a named little pet. Players are seen to by {@link PlayerNameTagSizeMixin}. */
@Mixin(EntityRenderer.class)
abstract class NameTagSizeMixin {
	private static final String DRAW = "renderNameTag(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/network/chat/Component;"
		+ "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IF)V";

	@Inject(method = DRAW, at = @At("HEAD"))
	private void shrinkbeyond$fit(
		Entity entity, Component name, PoseStack pose, MultiBufferSource buffers, int light, float partialTick, CallbackInfo info
	) {
		pose.pushPose();
		if (!(entity instanceof Player)) {
			NameTags.fit(entity, pose, partialTick);
		}
	}

	@Inject(method = DRAW, at = @At("RETURN"))
	private void shrinkbeyond$leaveTheRest(
		Entity entity, Component name, PoseStack pose, MultiBufferSource buffers, int light, float partialTick, CallbackInfo info
	) {
		pose.popPose();
	}
}
