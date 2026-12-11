package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.play.BigNeighbours;

/** Big comparators read little containers, and little ones read big containers and little furnaces. */
@Mixin(ComparatorBlock.class)
abstract class AcrossComparatorMixin {
	@Inject(method = "getInputSignal", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$readOtherSizes(Level level, BlockPos pos, BlockState state, CallbackInfoReturnable<Integer> info) {
		info.setReturnValue(BigNeighbours.compared(level, pos, state, info.getReturnValue()));
	}
}
