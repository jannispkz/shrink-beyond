package shrinkbeyond.depth;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.Strategy;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraftforge.server.ServerLifecycleHooks;
import shrinkbeyond.mixin.ChunkMapAccessor;

/** What all the small worlds have in common: one biome and no caves, villages or mineshafts. */
public abstract class DepthGenerator extends ChunkGenerator {
	private static final Strategy<BlockState> STATES = Strategy.createForBlockStates(Block.BLOCK_STATE_REGISTRY);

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
		PalettedContainer<BlockState> states = new PalettedContainer<>(state, STATES);
		chunk.getSections()[section] = new LevelChunkSection(states, old.getBiomes());
	}

	/** Puts the blocks in, all at once. */
	protected abstract CompletableFuture<ChunkAccess> fill(ChunkAccess chunk);

	@Override
	public CompletableFuture<ChunkAccess> buildTerrain(
		ChunkAccess chunk, Blender blender, RandomState random, StructureManager structures, @Nullable WorldGenRegion region, Set<Holder<Biome>> biomes
	) {
		return this.fill(chunk);
	}

	@Override
	public void spawnOriginalMobs(WorldGenRegion region) {
	}

	/** Nothing lives here by itself, even where the biome is a real one. */
	@Override
	public WeightedList<MobSpawnSettings.SpawnerData> getMobsAt(Level level, StructureManager structures, MobCategory category, BlockPos pos) {
		return WeightedList.of();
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
	public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
		return new NoiseColumn(level.getMinY(), 1);
	}

	@Override
	public void addDebugScreenInfo(BiConsumer<String, String> lines, RandomState random, BlockPos pos, SamplerContext samplers) {
	}
}
