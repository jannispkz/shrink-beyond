package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.QuadInstance;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockModelLighter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.Canvas;
import shrinkbeyond.client.HoleLight;
import shrinkbeyond.client.Look;
import shrinkbeyond.client.OwnPart;
import shrinkbeyond.client.QuadPart;

/**
 * Smooth lighting expects faces on the outside of a block. Faces deeper inside would turn almost black, so those are
 * drawn without it. Their shadows come from the pixel model instead.
 */
@Mixin(ModelBlockRenderer.class)
abstract class ModelBlockRendererMixin {
	@Unique
	private static final String DRAW = "(Lnet/minecraft/client/renderer/block/BlockQuadOutput;FFFLjava/util/List;Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)V";

	@Shadow
	@Final
	private BlockModelLighter lighter;
	@Shadow
	@Final
	private boolean ambientOcclusion;
	@Shadow
	@Final
	private QuadInstance quadInstance;

	@Shadow
	protected abstract void tesselateAmbientOcclusion(
		BlockQuadOutput output, float x, float y, float z, List<BlockStateModelPart> parts, BlockAndTintGetter level, BlockState state, BlockPos pos
	);

	@Shadow
	protected abstract void tesselateFlat(
		BlockQuadOutput output, float x, float y, float z, List<BlockStateModelPart> parts, BlockAndTintGetter level, BlockState state, BlockPos pos
	);

	@Shadow
	protected abstract int getTintColor(BlockAndTintGetter level, BlockState state, BlockPos pos, int tintIndex);

	@Redirect(
		method = "tesselateBlock",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;tesselateAmbientOcclusion" + DRAW)
	)
	private void shrinkbeyond$drawSmooth(
		ModelBlockRenderer self, BlockQuadOutput output, float x, float y, float z, List<BlockStateModelPart> parts, BlockAndTintGetter level, BlockState state,
		BlockPos pos
	) {
		List<BlockStateModelPart> outside = this.shrinkbeyond$drawOwn(output, x, y, z, parts, level, state, pos);
		if (!outside.isEmpty()) {
			this.tesselateAmbientOcclusion(output, x, y, z, outside, level, state, pos);
		}
	}

	@Redirect(
		method = "tesselateBlock",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;tesselateFlat" + DRAW)
	)
	private void shrinkbeyond$drawFlat(
		ModelBlockRenderer self, BlockQuadOutput output, float x, float y, float z, List<BlockStateModelPart> parts, BlockAndTintGetter level, BlockState state,
		BlockPos pos
	) {
		List<BlockStateModelPart> outside = this.shrinkbeyond$drawOwn(output, x, y, z, parts, level, state, pos);
		if (!outside.isEmpty()) {
			this.tesselateFlat(output, x, y, z, outside, level, state, pos);
		}
	}

	/** Draws the parts the game has no good way for, and returns the others. */
	@Unique
	private List<BlockStateModelPart> shrinkbeyond$drawOwn(
		BlockQuadOutput output, float x, float y, float z, List<BlockStateModelPart> parts, BlockAndTintGetter level, BlockState state, BlockPos pos
	) {
		List<BlockStateModelPart> outside = null;
		for (int i = 0; i < parts.size(); i++) {
			BlockStateModelPart part = parts.get(i);
			boolean inside = part instanceof QuadPart walls && walls.inside();
			if (!inside && !(part instanceof OwnPart)) {
				if (outside != null) {
					outside.add(part);
				}
				continue;
			}
			if (outside == null) {
				outside = new ArrayList<>(parts.subList(0, i));
			}
			if (part instanceof OwnPart own) {
				own.draw(new Canvas(output, x, y, z, level, state, pos, this.lighter, this.ambientOcclusion, tint -> this.getTintColor(level, state, pos, tint)));
			} else {
				this.tesselateFlat(output, x, y, z, List.of(part), level, state, pos);
			}
		}
		return outside == null ? parts : outside;
	}

	@Inject(
		method = "putQuadWithTint",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/BlockQuadOutput;put(FFFLnet/minecraft/client/resources/model/geometry/BakedQuad;Lcom/mojang/blaze3d/vertex/QuadInstance;)V")
	)
	private void shrinkbeyond$addOwnLook(
		BlockQuadOutput output, float x, float y, float z, BlockAndTintGetter level, BlockState state, BlockPos pos, BakedQuad quad, CallbackInfo info
	) {
		HoleLight.shineOn(quad, this.quadInstance, level, pos);
		Look.addTo(quad, this.quadInstance);
	}
}
