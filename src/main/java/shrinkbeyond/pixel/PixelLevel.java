package shrinkbeyond.pixel;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.EnvironmentAttributeReader;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.blockscan.BlockMatcher;
import net.minecraft.world.level.blockscan.OrderedBlockMatcher;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.ticks.BlackholeTickAccess;
import net.minecraft.world.ticks.LevelTickAccess;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.interact.TinyShapes;

/**
 * The world the way tiny players see it: every pixel is a block, and positions count pixels. That way little fences
 * connect and little torches fall off by the game's own rules. Nothing really changes until {@link #write}.
 */
public final class PixelLevel implements LevelAccessor {
	/** More reactions than this in a row can only be things switching each other forever. */
	private static final int MOST_REACTIONS = 4096;

	private final Level level;
	private final Map<BlockPos, PixelGrid> grids = new HashMap<>();
	/** The blocks that were dug into, the way they were before. */
	private final Map<BlockPos, PixelGrid> undug = new HashMap<>();
	private final Map<BlockPos, Pixel> before = new LinkedHashMap<>();
	private final Map<BlockPos, Pixel> after = new LinkedHashMap<>();

	public PixelLevel(Level level) {
		this.level = level;
	}

	/** The normal block a pixel is in. */
	public static BlockPos blockOf(BlockPos pixel) {
		return new BlockPos(pixel.getX() >> 4, pixel.getY() >> 4, pixel.getZ() >> 4);
	}

	private static int indexOf(BlockPos pixel) {
		return PixelGrid.index(pixel.getX() & 15, pixel.getY() & 15, pixel.getZ() & 15);
	}

	/** Null when the block at that place cannot be changed by tiny players. */
	@Nullable
	private PixelGrid grid(BlockPos at) {
		BlockPos block = blockOf(at);
		if (!this.grids.containsKey(block)) {
			this.grids.put(block, this.level.isOutsideBuildHeight(block) || !this.level.isLoaded(block) ? null : Pixels.read(this.level, block));
		}
		return this.grids.get(block);
	}

	public boolean canChange(BlockPos at) {
		return this.grid(at) != null;
	}

	public Pixel pixel(BlockPos at) {
		Pixel changed = this.after.get(at);
		if (changed != null) {
			return changed;
		}
		PixelGrid grid = this.grid(at);
		return grid == null ? Pixel.AIR : grid.pixel(indexOf(at));
	}

	public void set(BlockPos at, Pixel pixel) {
		BlockPos key = at.immutable();
		this.before.putIfAbsent(key, this.pixel(key));
		this.after.put(key, pixel);
	}

	/**
	 * The piece a big block had at this spot before anyone dug there, when one of this kind fits there. Earth also fits
	 * where a stone or the grass on top of it was. Null when there was nothing like it.
	 */
	@Nullable
	public Pixel lost(BlockPos at, Block block) {
		PixelGrid grid = this.grid(at);
		if (grid == null || grid.origin().isAir()) {
			return null;
		}
		BlockState origin = grid.origin();
		Pixel was = this.undug.computeIfAbsent(blockOf(at), pos -> PixelGrid.undug(origin, pos)).pixel(indexOf(at));
		if (was.state().is(block)) {
			return was.isAir() ? null : was;
		}
		BlockState earth = Pixels.below(origin);
		boolean fits = was.state() == origin || was.state() == Pebbles.STONE && Pebbles.has(origin);
		return fits && earth.is(block) ? Pixel.natural(earth) : null;
	}

	/** What every changed pixel was before. */
	public Map<BlockPos, Pixel> before() {
		return this.before;
	}

	/** What every changed pixel is now. */
	public Map<BlockPos, Pixel> after() {
		return this.after;
	}

	/** The normal blocks that have changed pixels in them. */
	public Set<BlockPos> blocks() {
		Set<BlockPos> blocks = new HashSet<>();
		this.after.keySet().forEach(at -> blocks.add(blockOf(at)));
		return blocks;
	}

	/** Lets the little blocks next to every change react to it. */
	public void updateNeighbours() {
		Deque<BlockPos> changed = new ArrayDeque<>(this.after.keySet());
		int most = changed.size() + MOST_REACTIONS;
		for (int i = 0; i < most && !changed.isEmpty(); i++) {
			BlockPos at = changed.poll();
			for (Direction direction : Direction.values()) {
				BlockPos next = at.relative(direction);
				Pixel pixel = this.pixel(next);
				if (pixel.isBuilt()) {
					BlockState state = pixel.state().updateShape(this, this, next, direction.getOpposite(), at, this.getBlockState(at), this.getRandom());
					// Seagrass that comes off leaves its water behind.
					Pixel reacted = Pixel.built(state.isAir() ? pixel.state().getFluidState().createLegacyBlock() : state);
					if (reacted != pixel) {
						this.set(next, reacted);
						changed.add(next);
					}
				}
			}
		}
	}

	/** Puts all changes in the real world. Returns false, and changes nothing, when they do not fit. */
	public boolean write() {
		Map<BlockPos, PixelGrid.Editor> editors = this.editors();
		if (editors == null) {
			return false;
		}
		editors.forEach((block, editor) -> Pixels.write(this.level, block, editor.build()));
		return true;
	}

	/** Whether {@link #write} would work. */
	public boolean fits() {
		return this.editors() != null;
	}

	@Nullable
	private Map<BlockPos, PixelGrid.Editor> editors() {
		Map<BlockPos, PixelGrid.Editor> editors = new HashMap<>();
		for (Map.Entry<BlockPos, Pixel> change : this.after.entrySet()) {
			PixelGrid grid = this.grid(change.getKey());
			if (grid == null || !editors.computeIfAbsent(blockOf(change.getKey()), block -> grid.edit()).set(indexOf(change.getKey()), change.getValue())) {
				return null;
			}
		}
		return editors;
	}

	// What the rules of the game ask for

	@Override
	public BlockState getBlockState(BlockPos at) {
		Pixel pixel = this.pixel(at);
		if (!pixel.isAir() || this.canChange(at)) {
			// A piece of big stairs is just a cube to someone tiny.
			return pixel.isBuilt() || pixel.isAir() || Pixel.built(pixel.state()).isWhole() ? pixel.state() : Blocks.BARRIER.defaultBlockState();
		}
		BlockPos block = blockOf(at);
		BlockState state = this.level.getBlockState(block);
		if (state.is(Blocks.FROSTED_ICE)) {
			// Frozen water is as good as water for sugar cane.
			return state;
		}
		Vec3 inside = Vec3.atCenterOf(at).scale(1.0 / PixelGrid.SIZE).subtract(Vec3.atLowerCornerOf(block));
		VoxelShape holes = TinyShapes.of(state);
		VoxelShape shape = holes != null ? holes : state.getCollisionShape(this.level, block);
		return shape.toAabbs().stream().anyMatch(box -> box.contains(inside)) ? Blocks.BARRIER.defaultBlockState() : Blocks.AIR.defaultBlockState();
	}

	@Override
	public FluidState getFluidState(BlockPos at) {
		Pixel pixel = this.pixel(at);
		// Sugar cane finds a drop of water next to it.
		return pixel.isBuilt() ? pixel.state().getFluidState() : this.level.getFluidState(blockOf(at));
	}

	@Nullable
	@Override
	public BlockEntity getBlockEntity(BlockPos at) {
		return null;
	}

	@Override
	public boolean setBlock(BlockPos at, BlockState state, int flags, int limit) {
		this.set(at, Pixel.built(state));
		return true;
	}

	@Override
	public boolean removeBlock(BlockPos at, boolean moving) {
		return this.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
	}

	@Override
	public boolean destroyBlock(BlockPos at, boolean drops, @Nullable Entity entity, int limit) {
		return this.removeBlock(at, false);
	}

	@Override
	public boolean isStateAtPosition(BlockPos at, Predicate<BlockState> test) {
		return test.test(this.getBlockState(at));
	}

	@Override
	public boolean isFluidAtPosition(BlockPos at, Predicate<FluidState> test) {
		return test.test(this.getFluidState(at));
	}

	@Override
	public int getHeight() {
		return this.level.getHeight() * PixelGrid.SIZE;
	}

	@Override
	public int getMinY() {
		return this.level.getMinY() * PixelGrid.SIZE;
	}

	@Override
	public int getRawBrightness(BlockPos at, int darkening) {
		return this.level.getRawBrightness(blockOf(at), darkening);
	}

	@Override
	public int getHeight(Heightmap.Types type, int x, int z) {
		return this.level.getHeight(type, x >> 4, z >> 4) * PixelGrid.SIZE;
	}

	// Little blocks do nothing on their own, so there is nothing to schedule, hear or see

	@Override
	public LevelTickAccess<Block> getBlockTicks() {
		return BlackholeTickAccess.emptyLevelList();
	}

	@Override
	public LevelTickAccess<Fluid> getFluidTicks() {
		return BlackholeTickAccess.emptyLevelList();
	}

	@Override
	public void playSound(@Nullable Entity except, BlockPos at, SoundEvent sound, SoundSource source, float volume, float pitch) {
	}

	@Override
	public void addParticle(ParticleOptions particle, double x, double y, double z, double speedX, double speedY, double speedZ) {
	}

	@Override
	public void levelEvent(@Nullable Entity source, int event, BlockPos at, int data) {
	}

	@Override
	public void gameEvent(Holder<GameEvent> event, Vec3 at, GameEvent.Context context) {
	}

	@Override
	public List<Entity> getEntities(@Nullable Entity except, AABB area, Predicate<? super Entity> filter) {
		return List.of();
	}

	@Override
	public <T extends Entity> List<T> getEntities(EntityTypeTest<Entity, T> type, AABB area, Predicate<? super T> filter) {
		return List.of();
	}

	@Override
	public List<? extends Player> players() {
		return List.of();
	}

	// Everything else is the same as in the real world

	@Override
	public long nextSubTickCount() {
		return this.level.nextSubTickCount();
	}

	@Override
	public LevelData getLevelData() {
		return this.level.getLevelData();
	}


	@Nullable
	@Override
	public MinecraftServer getServer() {
		return this.level.getServer();
	}

	@Override
	public ChunkSource getChunkSource() {
		return this.level.getChunkSource();
	}

	@Override
	public RandomSource getRandom() {
		return this.level.getRandom();
	}

	@Nullable
	@Override
	public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean load) {
		return this.level.getChunk(x >> 4, z >> 4, status, load);
	}

	@Override
	public BlockMatcher findBlocksIn(BlockPos from, BlockPos to) {
		return new PixelMatcher(this, BlockPos.betweenClosed(from, to));
	}

	@Override
	public OrderedBlockMatcher findBlocksIn(Iterable<BlockPos> positions) {
		return new PixelMatcher(this, positions);
	}

	@Override
	public boolean hasChunk(int x, int z) {
		return this.level.hasChunk(x >> 4, z >> 4);
	}

	@Override
	public int getSkyDarken() {
		return this.level.getSkyDarken();
	}

	@Override
	public Holder<Biome> getBiome(int x, int y, int z) {
		return this.level.getBiome(x >> 4, y >> 4, z >> 4);
	}

	@Override
	public Holder<Biome> getUncachedBiome(int x, int y, int z) {
		return this.level.getUncachedBiome(x >> 4, y >> 4, z >> 4);
	}

	@Override
	public EnvironmentAttributeReader environmentAttributes() {
		return this.level.environmentAttributes();
	}

	@Override
	public boolean isClientSide() {
		return this.level.isClientSide();
	}

	@Override
	public int getSeaLevel() {
		return this.level.getSeaLevel() * PixelGrid.SIZE;
	}

	@Override
	public DimensionType dimensionType() {
		return this.level.dimensionType();
	}

	@Override
	public RegistryAccess registryAccess() {
		return this.level.registryAccess();
	}

	@Override
	public FeatureFlagSet enabledFeatures() {
		return this.level.enabledFeatures();
	}


	@Override
	public LevelLightEngine getLightEngine() {
		return this.level.getLightEngine();
	}

	@Override
	public WorldBorder getWorldBorder() {
		return this.level.getWorldBorder();
	}
}
