package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.circuit.Circuits;

/** Little sand stays where it was put, as it does in the world. */
@Mixin(FallingBlock.class)
abstract class CircuitFallingMixin {
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$stayPut(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo info) {
		if (Circuits.isHidden(level)) {
			info.cancel();
		}
	}
}
