package shrinkbeyond.mixin.client;

import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.oit.OitStage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.PixelShader;

@Mixin(ChunkSectionsToRender.class)
abstract class BlockPicturesMixin {
	@Inject(method = "renderLayers", at = @At("HEAD"))
	private void shrinkbeyond$givePictures(
		ChunkSectionLayer[] layers, GpuSampler sampler, RenderPass pass, GpuTextureView atlas, GpuTextureView lightmap,
		ChunkSectionsToRender.ImprovedFogTextures fog, boolean wireframe, OitStage stage, boolean hasWaterMask, CallbackInfo info
	) {
		PixelShader.givePictures(pass, atlas);
	}
}
