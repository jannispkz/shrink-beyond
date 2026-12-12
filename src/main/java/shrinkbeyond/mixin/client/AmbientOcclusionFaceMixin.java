package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.client.LightCache;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.Pixels;

/**
 * A block with a pixel missing shades the blocks around it like the whole one did. Otherwise the shadows on all of them
 * would jump with the first pixel. What lies behind its holes gets the light in them.
 */
@Mixin(targets = "net.minecraft.client.renderer.block.ModelBlockRenderer$AmbientOcclusionFace")
abstract class AmbientOcclusionFaceMixin {
	@Unique
	private static final String CACHE = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer$Cache;";
	@Unique
	private static final String WHERE = "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;)";

	@Redirect(
		method = "calculate",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;isViewBlocking(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z")
	)
	private boolean shrinkbeyond$hideCorners(BlockState state, BlockGetter level, BlockPos pos) {
		return state.isViewBlocking(level, pos) || Pixels.isStillSolid(level, pos, state);
	}

	@Redirect(method = "calculate", at = @At(value = "INVOKE", target = CACHE + "getShadeBrightness" + WHERE + "F", ordinal = 8))
	private float shrinkbeyond$openInFront(@Coerce Object cache, BlockState state, BlockAndTintGetter level, BlockPos pos) {
		return shrinkbeyond$inside(state, level, pos);
	}

	@Redirect(method = "calculate", at = @At(value = "INVOKE", target = CACHE + "getShadeBrightness" + WHERE + "F", ordinal = 9))
	private float shrinkbeyond$openAround(@Coerce Object cache, BlockState state, BlockAndTintGetter level, BlockPos pos) {
		return shrinkbeyond$inside(state, level, pos);
	}

	@Redirect(method = "calculate", at = @At(value = "INVOKE", target = CACHE + "getLightColor" + WHERE + "I", ordinal = 8))
	private int shrinkbeyond$ownLight(@Coerce Object cache, BlockState state, BlockAndTintGetter level, BlockPos pos) {
		return shrinkbeyond$light(cache, state, level, pos);
	}

	@Redirect(method = "calculate", at = @At(value = "INVOKE", target = CACHE + "getLightColor" + WHERE + "I", ordinal = 9))
	private int shrinkbeyond$lightInFront(@Coerce Object cache, BlockState state, BlockAndTintGetter level, BlockPos pos) {
		return shrinkbeyond$light(cache, state, level, pos);
	}

	@Unique
	private static float shrinkbeyond$inside(BlockState state, BlockAndTintGetter level, BlockPos pos) {
		// What could be seen through before, like leaves, had the faces behind it to be seen all along.
		return state.getBlock() instanceof PixelBlock && Pixels.material(level, pos).isSolidRender(level, pos) ? 1.0F : state.getShadeBrightness(level, pos);
	}

	@Unique
	private static int shrinkbeyond$light(Object cache, BlockState state, BlockAndTintGetter level, BlockPos pos) {
		return state.getBlock() instanceof PixelBlock
			? LevelRenderer.getLightColor(level, state, pos) : ((LightCache) cache).shrinkbeyond$lightAt(state, level, pos);
	}
}
