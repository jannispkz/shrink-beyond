package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.Drawn;
import shrinkbeyond.client.NameTags;

/** The names of players and creatures, and the score under one, are as big as whoever they belong to. */
@Mixin(EntityRenderer.class)
abstract class NameTagSizeMixin {
	private static final String DRAW = "submitNameDisplay(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;"
		+ "Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;I)V";

	@Inject(method = DRAW, at = @At("HEAD"))
	private void shrinkbeyond$fit(EntityRenderState state, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera, int offset, CallbackInfo info) {
		pose.pushPose();
		Entity wearer = Drawn.of(state);
		if (wearer != null && state.nameTagAttachment != null) {
			NameTags.fit(wearer, state.nameTagAttachment, pose);
		}
	}

	@Inject(method = DRAW, at = @At("RETURN"))
	private void shrinkbeyond$leaveTheRest(
		EntityRenderState state, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera, int offset, CallbackInfo info
	) {
		pose.popPose();
	}
}
