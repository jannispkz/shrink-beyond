package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.circuit.Circuits;

/**
 * The hidden world is lit all over, or little crops would fall off in the dark under things that are not really there.
 * How light it is for them is looked up where they really are.
 */
@Mixin(ThreadedLevelLightEngine.class)
abstract class CircuitLightMixin {
	@Shadow
	@Final
	private ChunkMap chunkMap;

	@Inject(method = "checkBlock", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$neverDark(BlockPos pos, CallbackInfo info) {
		if (Circuits.isHidden(((CircuitChunkMapAccessor) this.chunkMap).shrinkbeyond$level())) {
			info.cancel();
		}
	}
}
