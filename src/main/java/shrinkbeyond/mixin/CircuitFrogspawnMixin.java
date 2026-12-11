package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.FrogspawnBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.circuit.Circuits;

/** Nothing hatches in the hidden world. */
@Mixin(FrogspawnBlock.class)
abstract class CircuitFrogspawnMixin {
	@Inject(method = "hatchFrogspawn", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$notInThere(ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo info) {
		if (Circuits.isHidden(level)) {
			info.cancel();
		}
	}
}
