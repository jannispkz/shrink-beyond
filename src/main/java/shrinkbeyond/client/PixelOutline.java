package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.client.event.RenderHighlightEvent;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;

/** Shows which pixels you are about to dig. A second box shrinks into them while you are digging. */
public final class PixelOutline {
	private PixelOutline() {
	}

	public static void draw(RenderHighlightEvent.Block event) {
		PixelRegion region = PixelMining.target(Minecraft.getInstance());
		if (region == null) {
			return;
		}
		event.setCanceled(true);

		VertexConsumer lines = event.getMultiBufferSource().getBuffer(RenderType.lines());
		AABB box = outline(region).move(event.getCamera().getPosition().reverse());
		LevelRenderer.renderLineBox(event.getPoseStack(), lines, box.inflate(0.0005), 0.0F, 0.0F, 0.0F, 0.6F);

		float progress = PixelMining.progress(region);
		if (progress > 0.0F) {
			AABB shrinking = box.deflate(box.getXsize() * 0.5 * progress).inflate(0.0005);
			LevelRenderer.renderLineBox(event.getPoseStack(), lines, shrinking, 1.0F, 1.0F, 1.0F, 0.8F);
		}
	}

	/** A little door or torch has an outline of its own size. */
	private static AABB outline(PixelRegion region) {
		PixelGrid grid = Shells.diggable(Minecraft.getInstance().level, region.pos());
		Pixel pixel = grid.pixel(region.corner());
		if (region.size() > 1 || pixel.isAir() || pixel.isWhole()) {
			return region.box();
		}
		AABB little = pixel.shape().bounds();
		double size = 1.0 / PixelGrid.SIZE;
		return new AABB(little.getMinPosition().scale(size), little.getMaxPosition().scale(size)).move(region.box().getMinPosition());
	}
}
