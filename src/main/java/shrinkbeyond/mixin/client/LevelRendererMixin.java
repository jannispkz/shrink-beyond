package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.client.Skies;
import shrinkbeyond.client.Titans;
import shrinkbeyond.client.TravelView;

@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void shrinkbeyond$begin(
		GraphicsResourceAllocator memory, boolean outlines, CameraRenderState camera, GpuBufferSlice fog, boolean depth, CallbackInfo info
	) {
		Skies.beginWorld(Minecraft.getInstance().gameRenderer.mainCamera());
	}

	@Inject(method = "render", at = @At("RETURN"))
	private void shrinkbeyond$end(
		GraphicsResourceAllocator memory, boolean outlines, CameraRenderState camera, GpuBufferSlice fog, boolean depth, CallbackInfo info
	) {
		Skies.endWorld(Minecraft.getInstance().gameRenderer.mainCamera());
	}

	@Inject(method = "shouldRenderSky", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$alwaysDrawOurs(CallbackInfoReturnable<Boolean> info) {
		info.setReturnValue(Skies.isNeeded(info.getReturnValueZ()));
	}

	/** The clouds of the new world would be in front of the old sky. */
	@Inject(method = "shouldRenderClouds", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$hideClouds(CallbackInfoReturnable<Boolean> info) {
		if (TravelView.isSkyHidden()) {
			info.setReturnValue(false);
		}
	}

	@Inject(method = "executeSolid", at = @At("RETURN"))
	private void shrinkbeyond$drawFarGiants(
		ChunkSectionsToRender land, ChunkSectionsToRender.ImprovedFogTextures fog, FeatureRenderDispatcher.PreparedFrame things, RenderPass pass, boolean boats,
		CallbackInfo info
	) {
		Titans.draw(pass);
	}
}
