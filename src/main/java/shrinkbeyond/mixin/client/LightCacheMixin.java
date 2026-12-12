package shrinkbeyond.mixin.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.client.LightCache;
import shrinkbeyond.pixel.Pixels;

/** The corners of other blocks are lit past a dug block the way they were when it was whole, where it has no light. */
@Mixin(targets = "net.minecraft.client.renderer.block.ModelBlockRenderer$Cache")
abstract class LightCacheMixin implements LightCache {
	@Shadow
	public abstract int getLightColor(BlockState state, BlockAndTintGetter level, BlockPos pos);

	@Inject(method = "getLightColor", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$stayDark(BlockState state, BlockAndTintGetter level, BlockPos pos, CallbackInfoReturnable<Integer> info) {
		if (Pixels.isStillSolid(level, pos, state)) {
			info.setReturnValue(0);
		}
	}

	@Override
	public int shrinkbeyond$lightAt(BlockState state, BlockAndTintGetter level, BlockPos pos) {
		return this.getLightColor(state, level, pos);
	}
}
