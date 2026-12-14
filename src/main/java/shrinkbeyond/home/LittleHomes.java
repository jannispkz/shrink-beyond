package shrinkbeyond.home;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.util.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import shrinkbeyond.Rules;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.config.Settings;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.LittleContainer;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.wild.TinyMonsters;

/**
 * Homes that somebody tiny left behind: in the foot of a tree, in a meadow, and in village houses, where they are behind a
 * hole in the wall, under a bed, or have their own door to the outside. They are built the moment a piece of the world is
 * there for the first time, each in a single block and the one in front of it, with things anyone tiny could have built
 * themselves.
 */
public final class LittleHomes {
	public static final ResourceKey<LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE, ShrinkBeyond.id("chests/little_home"));

	/** One in this many chunks has one, where there is a place for it. Finding one should feel like finding a dungeon. */
	private static final int TREES = 80;
	private static final int FLOWERS = 120;
	private static final int WALLS = 4;
	private static final int BEDS = 3;
	private static final int OUTSIDES = 7;
	/** One in this many was left a long time ago. */
	private static final int ABANDONED = 3;
	private static final int WIDEST_ROOM = 10;
	private static final int SALT = 7161616;
	private static final int CHUNKS_PER_TICK = 4;

	/** New chunks that were not looked at yet. The game does not like them to change while they load. */
	private static final Queue<ChunkPos> FRESH = new ConcurrentLinkedQueue<>();

	/** A block for a home, and the side its front goes on. */
	public record Place(BlockPos block, Direction front) {
	}

	private LittleHomes() {
	}

	public static void register() {
		ChunkEvent.Load.BUS.addListener(event -> {
			// Land from an older version counts as new too, as the game goes over it once more. It got its homes back then.
			if (event.isNewChunk() && !event.getChunk().isOldNoiseGeneration() && event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD
				&& level.getServer().getWorldGenSettings().options().generateStructures()) {
				FRESH.add(event.getChunk().getPos());
			}
		});
		TickEvent.LevelTickEvent.Post.BUS.addListener(event -> {
			if (event.level() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD) {
				look(level);
			}
		});
		LevelEvent.Unload.BUS.addListener(event -> {
			if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD) {
				FRESH.clear();
			}
		});
	}

	private static void look(ServerLevel level) {
		for (int i = 0; i < CHUNKS_PER_TICK; i++) {
			ChunkPos pos = FRESH.poll();
			if (pos == null) {
				return;
			}
			LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x(), pos.z());
			if (chunk != null) {
				settle(level, chunk);
			}
		}
	}

	/**
	 * Whether this chunk is one of those that may have a home when only so many out of a hundred do. The dice are its own,
	 * so the homes there are stay the same ones, however many there should be.
	 */
	public static boolean isWanted(long seed, ChunkPos chunk, int percent) {
		WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
		random.setLargeFeatureWithSalt(seed, chunk.x(), chunk.z(), SALT + 1);
		return random.nextInt(100) < percent;
	}

	/** Maybe builds one in a new chunk. The same world always has them in the same places. */
	private static void settle(ServerLevel level, LevelChunk chunk) {
		ChunkPos pos = chunk.getPos();
		WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
		random.setLargeFeatureWithSalt(level.getSeed(), pos.x(), pos.z(), SALT);
		boolean inTree = random.nextInt(TREES) == 0;
		boolean byFlower = random.nextInt(FLOWERS) == 0;
		boolean inWall = random.nextInt(WALLS) == 0;
		boolean underBed = random.nextInt(BEDS) == 0;
		boolean outside = random.nextInt(OUTSIDES) == 0;
		if (!isWanted(level.getSeed(), pos, Settings.ofServer().littleHomes())) {
			return;
		}
		if (underBed && build(level, random, beds(level, chunk), Kind.BED)
			|| inWall && build(level, random, walls(level, chunk, false), Kind.WALL)
			|| outside && build(level, random, walls(level, chunk, true), Kind.OUTSIDE)
			|| inTree && build(level, random, trees(level, pos), Kind.TREE)) {
			return;
		}
		if (byFlower) {
			build(level, random, flowers(level, pos, random), Kind.CAMP);
		}
	}

	public enum Kind {
		/** In the foot of a tree, with a door and a garden. */
		TREE,
		/** Out in a meadow, all by itself. */
		CAMP,
		/** Behind a hole in the wall of a room. */
		WALL,
		/** In the wall of a house too, but with a door to the outside and a garden. */
		OUTSIDE,
		/** In the floor under a bed. */
		BED
	}

	private static boolean build(ServerLevel level, RandomSource random, List<Place> places, Kind kind) {
		return !places.isEmpty() && build(level, random, Util.getRandom(places, random), kind, random.nextInt(ABANDONED) == 0);
	}

	/** Builds a home there, with what is in its chest. Returns false when it does not fit. */
	public static boolean build(ServerLevel level, RandomSource random, Place place, Kind kind, boolean abandoned) {
		BlockPos block = place.block();
		BlockPos front = block.relative(place.front());
		boolean garden = isOpen(level.getBlockState(front)) && level.getBlockState(front.above()).isAir() && kind != Kind.WALL && kind != Kind.BED;
		if (kind == Kind.CAMP && garden && random.nextInt(4) == 0) {
			// Somebody moved into a pumpkin.
			level.setBlock(block, Blocks.PUMPKIN.defaultBlockState(), Block.UPDATE_ALL);
		} else if (kind == Kind.CAMP) {
			garden = false;
		}
		HomePlan plan = new HomePlan(new PixelLevel(level), block, place.front(), random.nextBoolean());
		HomeStyle style = HomeStyle.pick(random, level.getBlockState(block), kind == Kind.TREE);
		switch (kind) {
			case WALL -> {
				HomeRooms.build(plan, style, true);
				HomeFronts.hole(plan, style);
			}
			case BED -> HomeDens.build(plan, style);
			case CAMP, TREE, OUTSIDE -> {
				if (kind == Kind.CAMP && !garden) {
					HomeCamps.build(plan, style);
				} else {
					HomeRooms.build(plan, style, false);
					if (garden) {
						HomeFronts.garden(plan, style);
					}
					HomeFronts.door(plan, style, garden);
				}
			}
		}
		if (abandoned) {
			HomeDecay.age(plan, random, garden ? 31 : 15);
		}
		if (!plan.build() || !(level.getBlockEntity(block) instanceof PixelBlockEntity home)) {
			return false;
		}
		LittleContainer container = home.container(plan.chest());
		if (container != null) {
			stock(level, random, container, block, abandoned ? 2 : 1);
		}
		if (abandoned && level.getDifficulty() != Difficulty.PEACEFUL && level.getGameRules().get(Rules.TINY_MONSTERS.get())) {
			BlockPos corner = plan.roomForSpider(random);
			Spider spider = corner == null ? null : TinyMonsters.create(level);
			if (spider != null) {
				spider.snapTo(Vec3.atBottomCenterOf(corner).add(0.0, 0.01, 0.0).scale(1.0 / 16.0));
				spider.setPersistenceRequired();
				level.addFreshEntity(spider);
			}
		}
		return true;
	}

	private static void stock(ServerLevel level, RandomSource random, LittleContainer container, BlockPos block, int times) {
		LootTable table = level.getServer().reloadableRegistries().getLootTable(LOOT);
		LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(block)).create(LootContextParamSets.CHEST);
		List<Integer> slots = new ArrayList<>();
		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			slots.add(slot);
		}
		Util.shuffle(slots, random);
		for (int i = 0; i < times; i++) {
			for (ItemStack stack : table.getRandomItems(params, random.nextLong())) {
				if (!slots.isEmpty() && !stack.isEmpty()) {
					container.setItem(slots.removeLast(), TinyItem.shrink(stack));
				}
			}
		}
	}

	// Where they go

	/** The feet of trees, with room for a door. */
	private static List<Place> trees(ServerLevel level, ChunkPos chunk) {
		List<Place> places = new ArrayList<>();
		for (BlockPos top : tops(level, chunk)) {
			BlockPos foot = top;
			while (isTrunk(level.getBlockState(foot.below()))) {
				foot = foot.below();
			}
			if (isTrunk(level.getBlockState(foot)) && top.getY() - foot.getY() >= 2 && level.getBlockState(foot.below()).is(BlockTags.SUBSTRATE_OVERWORLD)) {
				for (Direction side : Direction.Plane.HORIZONTAL) {
					BlockPos front = foot.relative(side);
					if (isOpen(level.getBlockState(front)) && level.getBlockState(front.above()).isAir() && level.getBlockState(front.below()).isFaceSturdy(level, front.below(), Direction.UP)) {
						places.add(new Place(foot, side));
					}
				}
			}
		}
		return places;
	}

	/** Grass right next to a flower. */
	private static List<Place> flowers(ServerLevel level, ChunkPos chunk, RandomSource random) {
		List<Place> places = new ArrayList<>();
		for (BlockPos ground : tops(level, chunk)) {
			BlockState flower = level.getBlockState(ground.above());
			if (flower.is(BlockTags.FLOWERS) || flower.is(Blocks.RED_MUSHROOM) || flower.is(Blocks.BROWN_MUSHROOM)) {
				for (Direction side : Direction.Plane.HORIZONTAL) {
					BlockPos beside = ground.relative(side).above();
					BlockState there = level.getBlockState(beside);
					if ((there.isAir() || there.is(Blocks.SHORT_GRASS)) && level.getBlockState(beside.above()).isAir()
						&& level.getBlockState(beside.below()).is(Blocks.GRASS_BLOCK)) {
						places.add(new Place(beside, Direction.Plane.HORIZONTAL.getRandomDirection(random)));
					}
				}
			}
		}
		return places;
	}

	/** The houses of a village that reach into this chunk. */
	private static List<BoundingBox> houses(ServerLevel level, LevelChunk chunk) {
		var structures = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
		List<BoundingBox> houses = new ArrayList<>();
		for (StructureStart start : level.structureManager().startsForStructure(
			chunk.getPos().x(), chunk.getPos().z(), (Structure structure) -> structures.wrapAsHolder(structure).is(StructureTags.VILLAGE)
		)) {
			for (StructurePiece piece : start.getPieces()) {
				if (piece instanceof PoolElementStructurePiece part && part.getElement().toString().contains("/houses/")) {
					BoundingBox house = part.getBoundingBox();
					int fromX = Math.max(house.minX(), chunk.getPos().getMinBlockX() + 2);
					int toX = Math.min(house.maxX(), chunk.getPos().getMaxBlockX() - 2);
					int fromZ = Math.max(house.minZ(), chunk.getPos().getMinBlockZ() + 2);
					int toZ = Math.min(house.maxZ(), chunk.getPos().getMaxBlockZ() - 2);
					if (fromX <= toX && fromZ <= toZ) {
						houses.add(new BoundingBox(fromX, house.minY(), fromZ, toX, house.maxY(), toZ));
					}
				}
			}
		}
		return houses;
	}

	/** The walls of village houses, down at the floor. The front is in the room, or outside where there is grass for a garden. */
	private static List<Place> walls(ServerLevel level, LevelChunk chunk, boolean outside) {
		List<Place> places = new ArrayList<>();
		for (BoundingBox house : houses(level, chunk)) {
			for (BlockPos pos : BlockPos.betweenClosed(house.minX(), house.minY(), house.minZ(), house.maxX(), Math.min(house.maxY(), house.minY() + 3), house.maxZ())) {
				if (!isWall(level, pos) || !isWall(level, pos.above()) || !level.getBlockState(pos.below()).isSolidRender()) {
					continue;
				}
				for (Direction side : Direction.Plane.HORIZONTAL) {
					BlockPos front = pos.relative(side);
					BlockPos back = pos.relative(side.getOpposite());
					if (outside ? isYard(level, front, side) : isRoom(level, chunk.getPos(), front) && (level.getBlockState(back).isSolidRender() || level.canSeeSky(back))) {
						places.add(new Place(pos.immutable(), side));
					}
				}
			}
		}
		return places;
	}

	/** Roofed over, with a floor to come from and walls on all sides but maybe one. Under the edge of a roof is still outside. */
	private static boolean isRoom(ServerLevel level, ChunkPos chunk, BlockPos pos) {
		BlockState floor = level.getBlockState(pos.below());
		return level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir() && !level.canSeeSky(pos)
			&& floor.isFaceSturdy(level, pos.below(), Direction.UP) && !floor.is(BlockTags.SUBSTRATE_OVERWORLD) && !floor.is(BlockTags.SAND) && !floor.is(Blocks.GRAVEL)
			&& Direction.Plane.HORIZONTAL.stream().filter(side -> {
				for (int far = 1; far <= WIDEST_ROOM; far++) {
					BlockPos next = pos.above().relative(side, far);
					// What is in the next chunk may not be there yet.
					if (!chunk.equals(ChunkPos.containing(next)) || !level.getBlockState(next).isAir()) {
						return true;
					}
				}
				return false;
			}).count() >= 3;
	}

	/** Grass under the open sky or the edge of a roof, where a garden is in nobody's way. */
	private static boolean isYard(ServerLevel level, BlockPos pos, Direction side) {
		if (!isOpen(level.getBlockState(pos)) || !level.getBlockState(pos.above()).isAir() || !level.canSeeSky(pos.above().relative(side))
			|| !level.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK)) {
			return false;
		}
		for (Direction next : Direction.Plane.HORIZONTAL) {
			BlockPos beside = pos.relative(next);
			if (next != side.getOpposite() && !isOpen(level.getBlockState(beside)) || level.getBlockState(beside.relative(side.getOpposite())).getBlock() instanceof DoorBlock) {
				return false;
			}
		}
		return true;
	}

	/** The floor under the beds of village houses, open to the side that faces the room. */
	private static List<Place> beds(ServerLevel level, LevelChunk chunk) {
		List<Place> places = new ArrayList<>();
		for (BoundingBox house : houses(level, chunk)) {
			for (BlockPos bed : BlockPos.betweenClosed(house.minX(), house.minY(), house.minZ(), house.maxX(), house.maxY(), house.maxZ())) {
				BlockPos floor = bed.below();
				if (!(level.getBlockState(bed).getBlock() instanceof AbstractBedBlock) || !isWhole(level, floor) || !level.getBlockState(floor.below()).isSolidRender()) {
					continue;
				}
				for (Direction side : Direction.Plane.HORIZONTAL) {
					BlockPos next = floor.relative(side);
					if (isRoom(level, chunk.getPos(), next.above()) && Direction.Plane.HORIZONTAL.stream().map(floor::relative).allMatch(beside -> level.getBlockState(beside).isSolidRender())) {
						places.add(new Place(floor.immutable(), side));
					}
				}
			}
		}
		return places;
	}

	private static boolean isWall(ServerLevel level, BlockPos pos) {
		return isWhole(level, pos) && !level.getBlockState(pos).is(BlockTags.SUBSTRATE_OVERWORLD);
	}

	private static boolean isWhole(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return Pixels.isMaterial(state) && Block.isShapeFullBlock(state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) && state.canOcclude()
			&& !(state.getBlock() instanceof HorizontalDirectionalBlock) && isClosed(level, pos);
	}

	/** Not like a bookshelf, which has gaps between its books. */
	private static boolean isClosed(ServerLevel level, BlockPos pos) {
		PixelGrid grid = Pixels.read(level, pos);
		return grid != null && Direction.stream().allMatch(grid::isSideSolid);
	}

	/** The highest blocks of a chunk, away from its edges, in no order. */
	private static List<BlockPos> tops(ServerLevel level, ChunkPos chunk) {
		List<BlockPos> tops = new ArrayList<>();
		for (int x = 3; x < 13; x++) {
			for (int z = 3; z < 13; z++) {
				int blockX = chunk.getBlockX(x);
				int blockZ = chunk.getBlockZ(z);
				tops.add(new BlockPos(blockX, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, blockX, blockZ) - 1, blockZ));
			}
		}
		return tops;
	}

	private static boolean isTrunk(BlockState state) {
		return state.is(BlockTags.LOGS) && state.hasProperty(RotatedPillarBlock.AXIS) && state.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.Y
			&& Pixels.isMaterial(state);
	}

	private static boolean isOpen(BlockState state) {
		return state.canBeReplaced() && state.getFluidState().isEmpty();
	}
}
