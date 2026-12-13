package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ExperienceOrbRenderer;
import net.minecraft.world.entity.ExperienceOrb;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.size.TinyOrbs;
import shrinkbeyond.size.TinySize;

/** Experience from something tiny looks like any other, all of it made small. */
@Mixin(ExperienceOrbRenderer.class)
abstract class ExperienceOrbRendererMixin {
	@Inject(
		method = "render(Lnet/minecraft/world/entity/ExperienceOrb;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
		at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER)
	)
	private void shrinkbeyond$shrink(ExperienceOrb orb, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo info) {
		if (TinyOrbs.is(orb)) {
			float scale = (float) TinySize.TINY_SCALE;
			pose.scale(scale, scale, scale);
		}
	}
}
