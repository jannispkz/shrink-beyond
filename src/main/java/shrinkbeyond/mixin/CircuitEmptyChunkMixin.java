package shrinkbeyond.mixin;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.circuit.HiddenChunks;

/** New chunks of the hidden world come finished, so the game does not generate and keep hundreds of others around them. */
@Mixin(ChunkMap.class)
abstract class CircuitEmptyChunkMixin {
	@Shadow
	@Final
	ServerLevel level;

	@Inject(method = "createEmptyChunk", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$finished(ChunkPos pos, CallbackInfoReturnable<ChunkAccess> info) {
		if (Circuits.isHidden(this.level)) {
			info.setReturnValue(HiddenChunks.empty(this.level, pos));
		}
	}
}
