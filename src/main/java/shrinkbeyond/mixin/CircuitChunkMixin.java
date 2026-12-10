package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.circuit.Circuits;

/** Tiny circuits have to hear about every block that changes, in the world and in the hidden one. */
@Mixin(LevelChunk.class)
abstract class CircuitChunkMixin {
	@Shadow
	@Final
	Level level;

	@Inject(method = "setBlockState", at = @At("RETURN"))
	private void shrinkbeyond$noticed(BlockPos pos, BlockState state, boolean moved, CallbackInfoReturnable<BlockState> info) {
		if (!this.level.isClientSide && info.getReturnValue() != null) {
			Circuits.onBlockSet(this.level, pos);
		}
	}
}
