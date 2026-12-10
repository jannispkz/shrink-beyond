package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ArrowLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.layers.StuckInBodyLayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.GiantArrows;
import shrinkbeyond.giant.StuckArrows;

/** Arrows and bee stingers in a giant stay as small as they are, and arrows stay where they hit. */
@Mixin(StuckInBodyLayer.class)
abstract class StuckInBodyLayerMixin {
	@Shadow
	protected abstract int numStuck(LivingEntity entity);

	@Shadow
	protected abstract void renderStuckItem(PoseStack pose, MultiBufferSource buffers, int light, Entity entity, float x, float y, float z, float partialTick);

	@Inject(
		method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
		at = @At("HEAD"),
		cancellable = true
	)
	private void shrinkbeyond$keepTheirSize(
		PoseStack pose, MultiBufferSource buffers, int light, LivingEntity entity, float limbSwing, float limbSwingAmount, float partialTick,
		float age, float headYaw, float headPitch, CallbackInfo info
	) {
		if (entity.getScale() <= 1.0F && !GiantArrows.hasSpots(entity)) {
			return;
		}
		info.cancel();
		PlayerModel<?> model = (PlayerModel<?>) ((RenderLayer<?, ?>) (Object) this).getParentModel();
		boolean arrows = (Object) this instanceof ArrowLayer;
		float size = 1.0F / Math.max(1.0F, entity.getScale());
		RandomSource random = RandomSource.create(entity.getId());
		int stuck = this.numStuck(entity);
		for (int i = 0; i < stuck; i++) {
			// The same dice as the game, so that the ones nobody knows the spot of stay where it would put them.
			ModelPart part = model.getRandomModelPart(random);
			ModelPart.Cube box = part.getRandomCube(random);
			float x = random.nextFloat();
			float y = random.nextFloat();
			float z = random.nextFloat();

			pose.pushPose();
			StuckArrows.Spot spot = arrows ? GiantArrows.spot(entity, i) : null;
			Vector3f way;
			if (spot != null) {
				way = GiantArrows.place(model, pose, spot);
			} else {
				part.translateAndRotate(pose);
				pose.translate(Mth.lerp(x, box.minX, box.maxX) / 16.0F, Mth.lerp(y, box.minY, box.maxY) / 16.0F, Mth.lerp(z, box.minZ, box.maxZ) / 16.0F);
				way = new Vector3f(1.0F - 2.0F * x, 1.0F - 2.0F * y, 1.0F - 2.0F * z);
			}
			pose.scale(size, size, size);
			this.renderStuckItem(pose, buffers, light, entity, way.x, way.y, way.z, partialTick);
			pose.popPose();
		}
	}
}
