package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.pixel.PixelBlockEntity;

@Mixin(ModelBlockRenderer.class)
abstract class RenderFaceMixin {
	@Shadow
	@Final
	private boolean cull;

	/** A hollow block hides nothing where it has an opening, or the world could be seen through from inside. */
	@Inject(method = "shouldRenderFace", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$seeOut(BlockAndTintGetter level, BlockState state, Direction face, BlockPos next, CallbackInfoReturnable<Boolean> info) {
		if (!this.cull) {
			return;
		}
		BlockState other = level.getBlockState(next);
		if (TinyShapes.opensOn(other, face.getOpposite())
			|| Shells.isChanged(level, next, other) && !Block.isFaceFull(TinyShapes.of(other, level, next), face.getOpposite())) {
			info.setReturnValue(true);
		} else if (level.getBlockEntity(next) instanceof PixelBlockEntity pixels && !pixels.grid().origin().isAir()
			&& state.skipRendering(pixels.grid().origin(), face) && pixels.grid().isSideOriginal(face.getOpposite())) {
			// Glass next to dug glass is still one pane with it.
			info.setReturnValue(false);
		}
	}
}
