package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.circuit.Circuits;

/** Little hoppers do their work where they really are. Their copies in the hidden world would take things to nowhere. */
@Mixin(HopperBlockEntity.class)
abstract class CircuitHopperMixin {
	@Inject(method = "pushItemsTick", at = @At("HEAD"), cancellable = true)
	private static void shrinkbeyond$leaveItToTheRealOne(Level level, BlockPos pos, BlockState state, HopperBlockEntity hopper, CallbackInfo info) {
		if (Circuits.isHidden(level)) {
			info.cancel();
		}
	}
}
