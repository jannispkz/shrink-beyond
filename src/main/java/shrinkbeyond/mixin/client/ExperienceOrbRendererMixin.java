package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ExperienceOrbRenderer;
import net.minecraft.client.renderer.entity.state.ExperienceOrbRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.Drawn;
import shrinkbeyond.size.TinyOrbs;
import shrinkbeyond.size.TinySize;

/** Experience from something tiny looks like any other, all of it made small. */
@Mixin(ExperienceOrbRenderer.class)
abstract class ExperienceOrbRendererMixin {
	@Inject(
		method = "submit(Lnet/minecraft/client/renderer/entity/state/ExperienceOrbRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;"
			+ "Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
		at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER)
	)
	private void shrinkbeyond$shrink(ExperienceOrbRenderState state, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera, CallbackInfo info) {
		if (TinyOrbs.is(Drawn.of(state))) {
			float scale = (float) TinySize.TINY_SCALE;
			pose.scale(scale, scale, scale);
		}
	}
}
