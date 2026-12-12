package shrinkbeyond.circuit;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.ticks.ProtoChunkTicks;
import shrinkbeyond.mixin.CircuitSectionAccessor;

/**
 * Makes the empty chunks of the hidden world. The game would generate each one out of hundreds around it, and keep all
 * of those in memory for as long as it is used. There is nothing to generate, so they start out finished instead.
 */
public final class HiddenChunks {
	private HiddenChunks() {
	}

	public static ProtoChunk empty(ServerLevel level, ChunkPos pos) {
		Registry<Biome> biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
		// They are the same all the way up, and nothing ever writes in them.
		PalettedContainerRO<Holder<Biome>> everywhere = new PalettedContainer<>(
			biomes.asHolderIdMap(), biomes.getHolderOrThrow(Biomes.THE_VOID), PalettedContainer.Strategy.SECTION_BIOMES
		);
		LevelChunkSection[] sections = new LevelChunkSection[level.getSectionsCount()];
		for (int i = 0; i < sections.length; i++) {
			sections[i] = new LevelChunkSection(
				new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.AIR.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES), everywhere
			);
		}
		ProtoChunk chunk = new ProtoChunk(
			pos, UpgradeData.EMPTY, sections, new ProtoChunkTicks<>(), new ProtoChunkTicks<>(), level, biomes, null
		);
		Heightmap.primeHeightmaps(chunk, ChunkStatus.FULL.heightmapsAfter());
		chunk.setPersistedStatus(ChunkStatus.FULL);
		chunk.setUnsaved(false);
		return chunk;
	}

	/** What was saved of a chunk. Ones the game had only begun to generate are as good as empty. */
	public static ProtoChunk read(ServerLevel level, ProtoChunk chunk) {
		if (chunk.getPersistedStatus().isBefore(ChunkStatus.FULL)) {
			return empty(level, chunk.getPos());
		}
		PalettedContainerRO<Holder<Biome>> everywhere = chunk.getSection(0).getBiomes();
		for (LevelChunkSection section : chunk.getSections()) {
			((CircuitSectionAccessor) section).shrinkbeyond$setBiomes(everywhere);
		}
		return chunk;
	}
}
