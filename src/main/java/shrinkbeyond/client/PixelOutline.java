package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FaceInfo;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderHighlightEvent;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;

/** Shows which pixels you are about to dig, and the cracks in them while you are digging. */
public final class PixelOutline {
	private static final double PIXEL = 1.0 / PixelGrid.SIZE;

	private PixelOutline() {
	}

	public static void draw(RenderHighlightEvent.Block event) {
		PixelRegion region = PixelMining.target(Minecraft.getInstance());
		if (region == null) {
			return;
		}
		event.setCanceled(true);

		float progress = PixelMining.progress(region);
		if (progress > 0.0F) {
			crack(event, region, progress);
		}
		VertexConsumer lines = event.getMultiBufferSource().getBuffer(RenderType.lines());
		AABB box = outline(region).move(event.getCamera().getPosition().reverse());
		LevelRenderer.renderLineBox(event.getPoseStack(), lines, box.inflate(0.0001), 0.0F, 0.0F, 0.0F, 0.6F);
	}

	/** The cracks of a normal block, with the whole picture on every side of what is being dug. */
	private static void crack(RenderHighlightEvent.Block event, PixelRegion region, float progress) {
		PixelGrid grid = Shells.diggable(Minecraft.getInstance().level, region.pos());
		AABB box = region.box();
		Vec3 from = box.getMinPosition().subtract(event.getCamera().getPosition());
		PoseStack pose = event.getPoseStack();
		pose.pushPose();
		pose.translate(from.x, from.y, from.z);
		int stage = Math.min(ModelBakery.DESTROY_STAGE_COUNT - 1, (int) (progress * ModelBakery.DESTROY_STAGE_COUNT));
		VertexConsumer cracks = new SheetedDecalTextureGenerator(
			event.getMultiBufferSource().getBuffer(ModelBakery.DESTROY_TYPES.get(stage)), pose.last(), (float) (1.0 / box.getXsize())
		);
		region.forEach(index -> {
			Pixel pixel = grid.pixel(index);
			if (pixel.isAir()) {
				return;
			}
			int x = index & 15;
			int y = index >> 8;
			int z = index >> 4 & 15;
			Vec3 corner = new Vec3(x - region.x(), y - region.y(), z - region.z()).scale(PIXEL);
			for (AABB part : pixel.isWhole() ? List.of(new AABB(0.0, 0.0, 0.0, 1.0, 1.0, 1.0)) : pixel.shape().toAabbs()) {
				AABB placed = new AABB(part.getMinPosition().scale(PIXEL), part.getMaxPosition().scale(PIXEL)).move(corner);
				for (Direction side : Direction.values()) {
					if (!pixel.isWhole() || !isCovered(grid, region, x + side.getStepX(), y + side.getStepY(), z + side.getStepZ())) {
						face(cracks, pose.last(), placed, side);
					}
				}
			}
		});
		pose.popPose();
	}

	/** Whether another pixel being dug is right there, so there is no side to see in between. */
	private static boolean isCovered(PixelGrid grid, PixelRegion region, int x, int y, int z) {
		int size = region.size();
		if (x < region.x() || y < region.y() || z < region.z() || x >= region.x() + size || y >= region.y() + size || z >= region.z() + size) {
			return false;
		}
		Pixel pixel = grid.pixel(x, y, z);
		return !pixel.isAir() && pixel.isWhole();
	}

	private static void face(VertexConsumer vertices, PoseStack.Pose pose, AABB box, Direction side) {
		// In the order of the directions.
		float[] edges = {(float) box.minY, (float) box.maxY, (float) box.minZ, (float) box.maxZ, (float) box.minX, (float) box.maxX};
		for (int i = 0; i < 4; i++) {
			FaceInfo.VertexInfo corner = FaceInfo.fromFacing(side).getVertexInfo(i);
			vertices.addVertex(pose, edges[corner.xFace], edges[corner.yFace], edges[corner.zFace])
				.setColor(-1)
				.setUv(0.0F, 0.0F)
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(LightTexture.FULL_BRIGHT)
				.setNormal(pose, side.getStepX(), side.getStepY(), side.getStepZ());
		}
	}

	/** A little door or torch has an outline of its own size. */
	private static AABB outline(PixelRegion region) {
		PixelGrid grid = Shells.diggable(Minecraft.getInstance().level, region.pos());
		Pixel pixel = grid.pixel(region.corner());
		if (region.size() > 1 || pixel.isAir() || pixel.isWhole() || pixel.shape().isEmpty()) {
			return region.box();
		}
		AABB little = pixel.shape().bounds();
		return new AABB(little.getMinPosition().scale(PIXEL), little.getMaxPosition().scale(PIXEL)).move(region.box().getMinPosition());
	}
}
