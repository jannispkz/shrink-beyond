package shrinkbeyond.mixin.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.interact.TinyShapes;

@Mixin(Block.class)
abstract class RenderFaceMixin {
	/** A hollow block hides nothing where it has an opening, or the world could be seen through from inside. */
	@Inject(method = "shouldRenderFace", at = @At("HEAD"), cancellable = true)
	private static void shrinkbeyond$seeOut(BlockState state, BlockGetter level, BlockPos pos, Direction face, BlockPos next, CallbackInfoReturnable<Boolean> info) {
		BlockState other = level.getBlockState(next);
		if (TinyShapes.opensOn(other, face.getOpposite())
			|| Shells.isChanged(level, next, other) && !Block.isFaceFull(TinyShapes.of(other, level, next), face.getOpposite())) {
			info.setReturnValue(true);
		}
	}
}
