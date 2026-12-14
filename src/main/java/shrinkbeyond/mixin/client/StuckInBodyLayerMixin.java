package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ArrowLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.layers.StuckInBodyLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.Drawn;
import shrinkbeyond.client.GiantArrows;
import shrinkbeyond.giant.StuckArrows;

/** Arrows and bee stingers in a giant stay as small as they are, and arrows stay where they hit. */
@Mixin(StuckInBodyLayer.class)
abstract class StuckInBodyLayerMixin {
	@Shadow
	@Final
	private StuckInBodyLayer.PlacementStyle placementStyle;

	@Shadow
	protected abstract int numStuck(AvatarRenderState state);

	@Shadow
	protected abstract void submitStuckItem(PoseStack pose, SubmitNodeCollector drawing, int light, float x, float y, float z, int outline);

	@Shadow
	private static float snapToFace(float value) {
		throw new AssertionError();
	}

	@Inject(
		method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/AvatarRenderState;FF)V",
		at = @At("HEAD"),
		cancellable = true
	)
	private void shrinkbeyond$keepTheirSize(
		PoseStack pose, SubmitNodeCollector drawing, int light, AvatarRenderState state, float headYaw, float headPitch, CallbackInfo info
	) {
		Entity entity = Drawn.of(state);
		if (entity == null || state.scale <= 1.0F && !GiantArrows.hasSpots(entity)) {
			return;
		}
		info.cancel();
		PlayerModel model = (PlayerModel) ((RenderLayer<?, ?>) (Object) this).getParentModel();
		boolean arrows = (Object) this instanceof ArrowLayer;
		float size = 1.0F / Math.max(1.0F, state.scale);
		RandomSource random = RandomSource.createThreadLocalInstance(state.id);
		int stuck = this.numStuck(state);
		for (int i = 0; i < stuck; i++) {
			// The same dice as the game, so that the ones nobody knows the spot of stay where it would put them.
			ModelPart part = model.getRandomBodyPart(random);
			ModelPart.Cube box = part.getRandomCube(random);
			float x = random.nextFloat();
			float y = random.nextFloat();
			float z = random.nextFloat();
			if (this.placementStyle == StuckInBodyLayer.PlacementStyle.ON_SURFACE) {
				switch (random.nextInt(3)) {
					case 0 -> x = snapToFace(x);
					case 1 -> y = snapToFace(y);
					default -> z = snapToFace(z);
				}
			}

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
			this.submitStuckItem(pose, drawing, light, way.x, way.y, way.z, state.outlineColor);
			pose.popPose();
		}
	}
}
