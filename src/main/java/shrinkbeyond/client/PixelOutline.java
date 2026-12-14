package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FaceInfo;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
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

	/** Has the game draw this instead of its own outline, when there are pixels to dig. */
	public static void draw(RenderHighlightEvent.Block event) {
		Minecraft client = Minecraft.getInstance();
		PixelRegion region = PixelMining.target(client);
		// The game draws this one even where it leaves out its own.
		if (region == null || client.gui.hud.isHidden()) {
			return;
		}
		PixelGrid grid = Shells.diggable(client.level, region.pos());
		float progress = PixelMining.progress(region);
		VoxelShape outline = Shapes.create(outline(grid, region).move(BlockPos.ZERO.subtract(region.pos())).inflate(0.0001));
		// Behind the colours of a see-through block it would hardly show.
		boolean seeThrough = Models.of(client.level.getBlockState(region.pos())).hasMaterialFlag(BakedQuad.FLAG_TRANSLUCENT);
		event.setCustomRenderer((drawing, pose, state) -> {
			Vec3 from = Vec3.atLowerCornerOf(region.pos()).subtract(state.cameraRenderState.pos);
			pose.pushPose();
			pose.translate(from.x, from.y, from.z);
			if (progress > 0.0F) {
				crack(drawing, pose, grid, region, progress);
			}
			if (client.options.highContrastBlockOutline().get()) {
				drawing.submitShapeOutline(pose, outline, RenderTypes.lines(), 0xFF000000, 7.0F, seeThrough);
				drawing.submitShapeOutline(pose, outline, RenderTypes.linesDepthBias(), 0xFF57FFE1, width(client), seeThrough);
			} else {
				RenderType lines = client.gameRenderer.useImprovedTransparency() ? RenderTypes.linesTranslucentNoDepthWrite() : RenderTypes.linesTranslucent();
				drawing.submitShapeOutline(pose, outline, lines, ARGB.black(153), width(client), seeThrough);
			}
			pose.popPose();
		});
	}

	private static float width(Minecraft client) {
		return client.gameRenderer.gameRenderState().windowRenderState.appropriateLineWidth;
	}

	/** The cracks of a normal block, with the whole picture on every side of what is being dug. */
	private static void crack(SubmitNodeCollector drawing, PoseStack pose, PixelGrid grid, PixelRegion region, float progress) {
		pose.pushPose();
		pose.translate(region.x() * PIXEL, region.y() * PIXEL, region.z() * PIXEL);
		List<RenderType> stages = Minecraft.getInstance().gameRenderer.useImprovedTransparency() ? ModelBakery.DESTROY_TYPES_OIT : ModelBakery.DESTROY_TYPES;
		RenderType stage = stages.get(Math.min(stages.size() - 1, (int) (progress * stages.size())));
		drawing.submitCustomGeometry(pose, stage, (at, buffer) -> {
			VertexConsumer cracks = new SheetedDecalTextureGenerator(buffer, at, (float) (1.0 / region.box().getXsize()));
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
							face(cracks, at, placed, side);
						}
					}
				}
			});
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
		for (int i = 0; i < 4; i++) {
			FaceInfo.VertexInfo corner = FaceInfo.fromFacing(side).getVertexInfo(i);
			vertices.addVertex(pose, at(corner.xFace(), box), at(corner.yFace(), box), at(corner.zFace(), box))
				.setColor(-1)
				.setUv(0.0F, 0.0F)
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(LightCoordsUtil.FULL_BRIGHT)
				.setNormal(pose, side.getStepX(), side.getStepY(), side.getStepZ());
		}
	}

	private static float at(FaceInfo.Extent side, AABB box) {
		return side.select((float) box.minX, (float) box.minY, (float) box.minZ, (float) box.maxX, (float) box.maxY, (float) box.maxZ);
	}

	/** A little door or torch has an outline of its own size. */
	private static AABB outline(PixelGrid grid, PixelRegion region) {
		Pixel pixel = grid.pixel(region.corner());
		if (region.size() > 1 || pixel.isAir() || pixel.isWhole() || pixel.shape().isEmpty()) {
			return region.box();
		}
		AABB little = pixel.shape().bounds();
		return new AABB(little.getMinPosition().scale(PIXEL), little.getMaxPosition().scale(PIXEL)).move(region.box().getMinPosition());
	}
}
