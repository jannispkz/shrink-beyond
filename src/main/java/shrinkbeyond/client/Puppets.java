package shrinkbeyond.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import shrinkbeyond.mixin.client.GameRendererAccessor;

/** Draws creatures, models and text the way the game does, but when and where we want it. No fog hides any of it. */
final class Puppets {
	private Puppets() {
	}

	/**
	 * Only works while the game is not drawing the world itself.
	 *
	 * @param setup what to do with the open picture first
	 * @param view the way the camera looks
	 */
	static void draw(String name, RenderTarget picture, Consumer<RenderPass> setup, Matrix4f view, Consumer<SubmitNodeCollector> things) {
		SubmitNodeStorage storage = new SubmitNodeStorage();
		things.accept(storage);
		GameRenderer renderer = Minecraft.getInstance().gameRenderer;
		Matrix4fStack modelView = RenderSystem.getModelViewStack();
		GpuBufferSlice fog = RenderSystem.getShaderFog();
		modelView.pushMatrix();
		modelView.set(view);
		RenderSystem.setShaderFog(noFog());
		try (FeatureRenderDispatcher.PreparedFrame frame = renderer.featureRenderDispatcher().prepareFrame(storage)) {
			if (!frame.isEmpty()) {
				try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
					() -> "Shrink Beyond " + name, RenderPassLayouts.COLOR_DEPTH, picture.getColorTextureView(), picture.getDepthTextureView()
				)) {
					setup.accept(pass);
					RenderSystem.bindDefaultUniforms(pass);
					FeatureRenderDispatcher.renderAllFeatures(pass, frame);
				}
			}
		} finally {
			modelView.popMatrix();
			if (fog != null) {
				RenderSystem.setShaderFog(fog);
			}
		}
	}

	static GpuBufferSlice noFog() {
		return ((GameRendererAccessor) Minecraft.getInstance().gameRenderer).shrinkbeyond$fog().getBuffer(FogRenderer.FogMode.NONE);
	}
}
