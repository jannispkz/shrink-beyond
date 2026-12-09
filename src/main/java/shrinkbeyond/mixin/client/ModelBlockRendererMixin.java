package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.PixelModel;
import shrinkbeyond.client.RoomModel;

/**
 * Smooth lighting expects faces on the outside of a block. Faces deeper inside would turn almost black, so those are
 * drawn without it. Their shadows come from the pixel model instead.
 */
@Mixin(ModelBlockRenderer.class)
abstract class ModelBlockRendererMixin {
	@Shadow
	public abstract void tesselateBlock(
		BlockAndTintGetter level, BakedModel model, BlockState state, BlockPos pos, PoseStack pose, VertexConsumer vertices,
		boolean checkSides, RandomSource random, long seed, int overlay, ModelData data, RenderType type
	);

	@Inject(
		method = "tesselateBlock(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/client/resources/model/BakedModel;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZLnet/minecraft/util/RandomSource;JILnet/minecraftforge/client/model/data/ModelData;Lnet/minecraft/client/renderer/RenderType;)V",
		at = @At("HEAD"),
		cancellable = true
	)
	private void shrinkbeyond$splitPixels(
		BlockAndTintGetter level, BakedModel model, BlockState state, BlockPos pos, PoseStack pose, VertexConsumer vertices,
		boolean checkSides, RandomSource random, long seed, int overlay, ModelData data, RenderType type, CallbackInfo info
	) {
		if (model instanceof PixelModel pixels) {
			// The cracks of a block being broken come without data.
			data = pixels.getModelData(level, pos, state, data);
			// The game only knows whether a whole side is hidden. The model already left out every pixel that is.
			this.tesselateBlock(level, pixels.outside(), state, pos, pose, vertices, false, random, seed, overlay, data, type);
			this.tesselateBlock(level, pixels.inside(), state, pos, pose, vertices, checkSides, random, seed, overlay, data, type);
			info.cancel();
		} else if (model instanceof RoomModel room) {
			data = room.getModelData(level, pos, state, data);
			this.tesselateBlock(level, room.outer(), state, pos, pose, vertices, checkSides, random, seed, overlay, data, type);
			this.tesselateBlock(level, room.inner(), state, pos, pose, vertices, false, random, seed, overlay, data, type);
			info.cancel();
		}
	}
}
