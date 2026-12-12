package shrinkbeyond.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.circuit.HiddenChunks;

@Mixin(ChunkSerializer.class)
abstract class CircuitSavedChunkMixin {
	@Inject(method = "read", at = @At("RETURN"), cancellable = true)
	private static void shrinkbeyond$light(
		ServerLevel level, PoiManager poi, RegionStorageInfo storage, ChunkPos pos, CompoundTag tag, CallbackInfoReturnable<ProtoChunk> info
	) {
		if (Circuits.isHidden(level)) {
			info.setReturnValue(HiddenChunks.read(level, info.getReturnValue()));
		}
	}
}
