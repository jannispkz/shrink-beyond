package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.world.item.ItemDisplayContext;
import shrinkbeyond.pixel.FallingPixels;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.Pixels;

/** Draws a dug block on its way down with its holes. */
final class FallingPixelsRenderer extends EntityRenderer<FallingPixels, FallingPixelsRenderer.State> {
	private static final int[] NO_TINTS = {};

	private final Map<PixelGrid, ItemQuads> drawn = new WeakHashMap<>();

	static final class State extends EntityRenderState {
		private ItemQuads quads = ItemQuads.EMPTY;
	}

	private FallingPixelsRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 0.5F;
	}

	static void register() {
		ClientObjects.entity(Pixels.FALLING, FallingPixelsRenderer::new);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(FallingPixels falling, State state, float partialTick) {
		super.extractRenderState(falling, state, partialTick);
		state.quads = this.drawn.computeIfAbsent(falling.grid(), grid ->
			ItemQuads.split(PixelModel.alone(DugModel.NOWHERE, grid, falling.from()).stream().flatMap(List::stream).toList()));
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera) {
		pose.pushPose();
		pose.translate(-0.5, 0.0, -0.5);
		drawing.submitItem(
			pose, ItemDisplayContext.NONE, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor, NO_TINTS, state.quads, ItemStackRenderState.FoilType.NONE
		);
		pose.popPose();
		super.submit(state, pose, drawing, camera);
	}
}
