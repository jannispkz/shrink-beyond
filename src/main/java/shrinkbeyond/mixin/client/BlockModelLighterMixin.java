package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockModelLighter;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SpawnerBlock;
import net.minecraft.world.level.block.TrialSpawnerBlock;
import net.minecraft.world.level.block.VaultBlock;
import net.minecraft.world.level.block.WaterloggedTransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.Pixels;

/**
 * A block with a pixel missing shades the blocks around it like the whole one did. Otherwise the shadows on all of them
 * would jump with the first pixel. What lies behind its holes gets the light in them.
 */
@Mixin(BlockModelLighter.class)
abstract class BlockModelLighterMixin {
	@Unique
	private static final String CACHE = "Lnet/minecraft/client/renderer/block/BlockModelLighter$Cache;";
	@Unique
	private static final String WHERE = "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;)";

	@Shadow
	@Final
	private BlockPos.MutableBlockPos scratchPos;

	/** The game has only just looked at the place of this corner. */
	@Redirect(
		method = "prepareQuadAmbientOcclusion",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;isLightPermeable()Z")
	)
	private boolean shrinkbeyond$hideCorners(BlockState corner, BlockAndTintGetter level) {
		return corner.isLightPermeable() && !Pixels.isStillSolid(level, this.scratchPos, corner);
	}

	@Redirect(method = "prepareQuadAmbientOcclusion", at = @At(value = "INVOKE", target = CACHE + "getShadeBrightness" + WHERE + "F", ordinal = 8))
	private float shrinkbeyond$openInFront(BlockModelLighter.Cache cache, BlockState state, BlockAndTintGetter level, BlockPos pos) {
		return shrinkbeyond$inside(cache, state, level, pos);
	}

	@Redirect(method = "prepareQuadAmbientOcclusion", at = @At(value = "INVOKE", target = CACHE + "getShadeBrightness" + WHERE + "F", ordinal = 9))
	private float shrinkbeyond$openAround(BlockModelLighter.Cache cache, BlockState state, BlockAndTintGetter level, BlockPos pos) {
		return shrinkbeyond$inside(cache, state, level, pos);
	}

	@Redirect(method = "prepareQuadAmbientOcclusion", at = @At(value = "INVOKE", target = CACHE + "getLightCoords" + WHERE + "I", ordinal = 8))
	private int shrinkbeyond$ownLight(BlockModelLighter.Cache cache, BlockState state, BlockAndTintGetter level, BlockPos pos) {
		return shrinkbeyond$light(cache, state, level, pos);
	}

	@Redirect(method = "prepareQuadAmbientOcclusion", at = @At(value = "INVOKE", target = CACHE + "getLightCoords" + WHERE + "I", ordinal = 9))
	private int shrinkbeyond$lightInFront(BlockModelLighter.Cache cache, BlockState state, BlockAndTintGetter level, BlockPos pos) {
		return shrinkbeyond$light(cache, state, level, pos);
	}

	@Unique
	private static float shrinkbeyond$inside(BlockModelLighter.Cache cache, BlockState state, BlockAndTintGetter level, BlockPos pos) {
		// What could be seen through before, like leaves, had the faces behind it to be seen all along.
		return state.getBlock() instanceof PixelBlock && Pixels.material(level, pos).isSolidRender() ? 1.0F : cache.getShadeBrightness(state, level, pos);
	}

	@Unique
	private static int shrinkbeyond$light(BlockModelLighter.Cache cache, BlockState state, BlockAndTintGetter level, BlockPos pos) {
		return state.getBlock() instanceof PixelBlock
			? LightCoordsUtil.getLightCoords(LightCoordsUtil.BrightnessGetter.DEFAULT, level, state, pos) : cache.getLightCoords(state, level, pos);
	}

	/**
	 * The game lights every face of a full block from the block next to it. Cages are drawn out of little cubes, whose
	 * faces deeper inside are lit from the cage itself, or they would be black wherever the block next to them is solid.
	 */
	@Redirect(
		method = "prepareQuadShape",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;isCollisionShapeFullBlock(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z")
	)
	private boolean shrinkbeyond$lightCagesFromInside(BlockState state, BlockGetter level, BlockPos pos) {
		Block block = state.getBlock();
		boolean cage = block instanceof SpawnerBlock || block instanceof TrialSpawnerBlock || block instanceof VaultBlock
			|| block instanceof WaterloggedTransparentBlock;
		return !cage && state.isCollisionShapeFullBlock(level, pos);
	}
}
