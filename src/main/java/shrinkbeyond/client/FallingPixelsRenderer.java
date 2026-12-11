package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import shrinkbeyond.pixel.FallingPixels;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.Pixels;

/** Draws a dug block on its way down with its holes. */
final class FallingPixelsRenderer extends EntityRenderer<FallingPixels> {
	private final Map<PixelGrid, List<List<BakedQuad>>> drawn = new WeakHashMap<>();

	private FallingPixelsRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 0.5F;
	}

	static void register(IEventBus modBus) {
		modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> event.registerEntityRenderer(Pixels.FALLING.get(), FallingPixelsRenderer::new));
	}

	@Override
	public void render(FallingPixels falling, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
		pose.pushPose();
		pose.translate(-0.5, 0.0, -0.5);
		VertexConsumer buffer = buffers.getBuffer(Sheets.cutoutBlockSheet());
		for (List<BakedQuad> side : this.drawn.computeIfAbsent(falling.grid(), grid -> PixelModel.alone(DugModel.NOWHERE, grid, falling.from()))) {
			for (BakedQuad quad : side) {
				buffer.putBulkData(pose.last(), quad, 1.0F, 1.0F, 1.0F, 1.0F, light, OverlayTexture.NO_OVERLAY, true);
			}
		}
		pose.popPose();
		super.render(falling, yaw, partialTick, pose, buffers, light);
	}

	@Override
	public ResourceLocation getTextureLocation(FallingPixels falling) {
		return InventoryMenu.BLOCK_ATLAS;
	}
}
