package shrinkbeyond.mixin;

import net.minecraft.core.Registry;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.blending.BlendingData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.circuit.Circuits;

/**
 * The game wraps every finished chunk in one that has blank sections of its own, which nothing ever looks at. The hidden
 * world is so tall that they add up.
 */
@Mixin(ImposterProtoChunk.class)
abstract class CircuitImposterMixin extends ProtoChunk {
	private CircuitImposterMixin(ChunkPos pos, UpgradeData upgrade, LevelHeightAccessor height, Registry<Biome> biomes, BlendingData blending) {
		super(pos, upgrade, height, biomes, blending);
	}

	@Inject(method = "<init>", at = @At("TAIL"))
	private void shrinkbeyond$noBlanks(LevelChunk wrapped, boolean writes, CallbackInfo info) {
		if (Circuits.isHidden(wrapped.getLevel())) {
			System.arraycopy(wrapped.getSections(), 0, this.sections, 0, this.sections.length);
		}
	}
}
