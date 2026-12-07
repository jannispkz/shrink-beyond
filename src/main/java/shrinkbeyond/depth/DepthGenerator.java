package shrinkbeyond.depth;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraftforge.server.ServerLifecycleHooks;
import shrinkbeyond.mixin.ChunkMapAccessor;

/** What all the small worlds have in common: one biome and no caves, villages or mineshafts. */
public abstract class DepthGenerator extends ChunkGenerator {
	protected final Holder<Biome> biome;

	protected DepthGenerator(Holder<Biome> biome) {
		super(new FixedBiomeSource(biome));
		this.biome = biome;
	}

	protected static <T extends DepthGenerator> MapCodec<T> codec(Function<Holder<Biome>, T> generator) {
		return RecordCodecBuilder.mapCodec(instance -> instance.group(Biome.CODEC.fieldOf("biome").forGetter(made -> made.biome)).apply(instance, generator));
	}

	/**
	 * Saved data and other worlds may only be read on the main thread. It also works on these while it waits for a chunk,
	 * so that never gets stuck.
	 */
	protected static <T> CompletableFuture<T> onMainThread(Depth depth, Function<ServerLevel, T> read) {
		ServerLevel level = depth.get(ServerLifecycleHooks.getCurrentServer());
		return CompletableFuture.supplyAsync(() -> read.apply(level), ((ChunkMapAccessor) level.getChunkSource().chunkMap).shrinkbeyond$mainThread());
	}

	protected static void fillSection(ChunkAccess chunk, int section, BlockState state) {
		LevelChunkSection old = chunk.getSections()[section];
		PalettedContainer<BlockState> states = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, state, PalettedContainer.Strategy.SECTION_STATES);
		chunk.getSections()[section] = new LevelChunkSection(states, old.getBiomes());
	}

	@Override
	public abstract CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random, StructureManager structures, ChunkAccess chunk);

	@Override
	public void buildSurface(WorldGenRegion region, StructureManager structures, RandomState random, ChunkAccess chunk) {
	}

	@Override
	public void applyCarvers(
		WorldGenRegion region, long seed, RandomState random, BiomeManager biomes, StructureManager structures, ChunkAccess chunk, GenerationStep.Carving step
	) {
	}

	@Override
	public void spawnOriginalMobs(WorldGenRegion region) {
	}

	/** Nothing lives here by itself, even where the biome is a real one. */
	@Override
	public WeightedRandomList<MobSpawnSettings.SpawnerData> getMobsAt(Holder<Biome> biome, StructureManager structures, MobCategory category, BlockPos pos) {
		return WeightedRandomList.create();
	}

	@Override
	public int getGenDepth() {
		return 384;
	}

	@Override
	public int getMinY() {
		return -64;
	}

	@Override
	public int getSeaLevel() {
		return -64;
	}

	@Override
	public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
		return level.getMinBuildHeight();
	}

	@Override
	public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
		return new NoiseColumn(level.getMinBuildHeight(), new BlockState[] {Blocks.AIR.defaultBlockState()});
	}

	@Override
	public void addDebugScreenInfo(List<String> lines, RandomState random, BlockPos pos) {
	}
}
