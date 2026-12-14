package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.pixel.Pixels;

/** The corners of other blocks are lit past a dug block the way they were when it was whole. */
@Mixin(targets = "net.minecraft.client.renderer.block.BlockModelLighter$Cache")
abstract class LightCacheMixin {
	@Inject(method = "getLightCoords", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$stayDark(BlockState state, BlockAndTintGetter level, BlockPos pos, CallbackInfoReturnable<Integer> info) {
		if (Pixels.isStillSolid(level, pos, state)) {
			info.setReturnValue(0);
		}
	}
}
