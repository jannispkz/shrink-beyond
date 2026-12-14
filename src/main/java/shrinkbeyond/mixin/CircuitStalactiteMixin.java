package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.SpeleothemBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.circuit.Circuits;

/** A little icicle that melts breaks off, and what hung from it falls in the world, see LittleFalling. */
@Mixin(SpeleothemBlock.class)
abstract class CircuitStalactiteMixin {
	@Inject(method = "spawnFallingStalactite", at = @At("HEAD"), cancellable = true)
	private static void shrinkbeyond$breakOff(BlockState state, ServerLevel level, BlockPos pos, CallbackInfo info) {
		if (Circuits.isHidden(level)) {
			level.destroyBlock(pos, true);
			info.cancel();
		}
	}
}
