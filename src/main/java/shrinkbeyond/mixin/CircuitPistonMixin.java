package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.interact.Holes;

@Mixin(PistonBaseBlock.class)
abstract class CircuitPistonMixin {
	@Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
	private static void shrinkbeyond$partOfSomethingBig(
		BlockState state, Level level, BlockPos pos, Direction movement, boolean destroy, Direction facing, CallbackInfoReturnable<Boolean> info
	) {
		if (!state.isAir() && Circuits.isHidden(level) && Circuits.isFixed(level, pos)) {
			info.setReturnValue(false);
		}
	}

	/** A block that is pushed forgets its holes, and would be whole again. What breaks when it is pushed still does. */
	@Inject(method = "isPushable", at = @At("RETURN"), cancellable = true)
	private static void shrinkbeyond$dugInto(
		BlockState state, Level level, BlockPos pos, Direction movement, boolean destroy, Direction facing, CallbackInfoReturnable<Boolean> info
	) {
		if (info.getReturnValue() && state.getPistonPushReaction() != PushReaction.DESTROY && Holes.at(level, pos, state) != null) {
			info.setReturnValue(false);
		}
	}
}
