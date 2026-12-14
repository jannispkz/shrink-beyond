package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ParrotOnShoulderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.animal.parrot.Parrot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A parrot on a giant's shoulder stays as small as a parrot is. */
@Mixin(ParrotOnShoulderLayer.class)
abstract class GiantParrotLayerMixin {
	@Inject(
		method = "submitOnShoulder",
		at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V", shift = At.Shift.AFTER)
	)
	private void shrinkbeyond$keepItsSize(
		PoseStack pose, SubmitNodeCollector drawing, int light, AvatarRenderState player, Parrot.Variant parrot, float yaw, float pitch, boolean left,
		CallbackInfo info
	) {
		if (player.scale > 1.0F) {
			float size = 1.0F / player.scale;
			// It shrinks towards its feet, which are this far below the middle of its model.
			pose.translate(0.0F, 1.5F, 0.0F);
			pose.scale(size, size, size);
			pose.translate(0.0F, -1.5F, 0.0F);
		}
	}
}
