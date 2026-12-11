package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.circuit.Circuits;

/** The hidden world moves nothing down, little sand and stalactites fall in the world, see LittleFalling. */
@Mixin({FallingBlock.class, PointedDripstoneBlock.class})
abstract class CircuitFallingMixin {
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$stayPut(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo info) {
		if (Circuits.isHidden(level)) {
			info.cancel();
		}
	}
}
