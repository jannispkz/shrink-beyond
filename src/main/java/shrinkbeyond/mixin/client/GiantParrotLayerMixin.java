package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.ParrotModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ParrotRenderer;
import net.minecraft.client.renderer.entity.layers.ParrotOnShoulderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A parrot on a giant's shoulder stays as small as a parrot is. */
@Mixin(ParrotOnShoulderLayer.class)
abstract class GiantParrotLayerMixin {
	@Shadow
	@Final
	private ParrotModel model;

	@Inject(
		method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/player/Player;FFFFFF)V",
		at = @At("HEAD"),
		cancellable = true
	)
	private void shrinkbeyond$keepItsSize(
		PoseStack pose, MultiBufferSource buffers, int light, Player player, float limbSwing, float limbSwingAmount, float partialTick,
		float age, float headYaw, float headPitch, CallbackInfo info
	) {
		if (player.getScale() <= 1.0F) {
			return;
		}
		info.cancel();
		float size = 1.0F / player.getScale();
		for (boolean left : new boolean[] {true, false}) {
			CompoundTag parrot = left ? player.getShoulderEntityLeft() : player.getShoulderEntityRight();
			if (EntityType.byString(parrot.getString("id")).filter(type -> type == EntityType.PARROT).isEmpty()) {
				continue;
			}
			pose.pushPose();
			pose.translate(left ? 0.4F : -0.4F, player.isCrouching() ? -1.3F : -1.5F, 0.0F);
			// It shrinks towards its feet, which are this far below the middle of its model.
			pose.translate(0.0F, 1.5F, 0.0F);
			pose.scale(size, size, size);
			pose.translate(0.0F, -1.5F, 0.0F);
			VertexConsumer buffer = buffers.getBuffer(this.model.renderType(ParrotRenderer.getVariantTexture(Parrot.Variant.byId(parrot.getInt("Variant")))));
			this.model.renderOnShoulder(pose, buffer, light, OverlayTexture.NO_OVERLAY, limbSwing, limbSwingAmount, headYaw, headPitch, player.tickCount);
			pose.popPose();
		}
	}
}
