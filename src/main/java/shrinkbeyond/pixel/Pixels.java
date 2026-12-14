package shrinkbeyond.pixel;

import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.circuit.Working;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.play.LittleKeepsakes;
import shrinkbeyond.play.LittleSigns;
import shrinkbeyond.play.LittleStores;

/** Reads and writes the pixels of any block in the world, whether or not it has been changed before. */
public final class Pixels {
	/** Blocks that are not full cubes but can still be taken apart, like stairs and fences. */
	private static final TagKey<Block> SHAPED = TagKey.create(Registries.BLOCK, ShrinkBeyond.id("made_of_pixels"));
	private static final TagKey<Block> PROTECTED = TagKey.create(Registries.BLOCK, ShrinkBeyond.id("not_made_of_pixels"));

	/** Blocks that only have their own look on the topmost pixels. */
	private static final Map<Block, Block> BELOW_THE_TOP = Map.of(
		Blocks.GRASS_BLOCK, Blocks.DIRT,
		Blocks.PODZOL, Blocks.DIRT,
		Blocks.MYCELIUM, Blocks.DIRT,
		Blocks.DIRT_PATH, Blocks.DIRT,
		Blocks.FARMLAND, Blocks.DIRT,
		Blocks.CRIMSON_NYLIUM, Blocks.NETHERRACK,
		Blocks.WARPED_NYLIUM, Blocks.NETHERRACK
	);

	private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, ShrinkBeyond.ID);
	private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, ShrinkBeyond.ID);

	public static final RegistryObject<PixelBlock> BLOCK = BLOCKS.register("pixels", () -> new PixelBlock(
		BlockBehaviour.Properties.of().setId(BLOCKS.key("pixels"))
			.strength(1.5F, 3.0F)
			.dynamicShape()
			.forceSolidOn()
			.noLootTable()
			.lightLevel(state -> state.getValue(PixelBlock.LIGHT))
			.pushReaction(PushReaction.IMMOVEABLE)
			// A dug block is still stone, wood or sand, see PixelBlock.
			.isValidSpawn((state, level, pos, type) -> canSpawnOn(level, pos, type))
			.isRedstoneConductor((state, level, pos) -> conducts(level, pos))
			.ignitedByLava()
			.randomTicks()
			.isSuffocating((state, level, pos) -> false)
			.isViewBlocking((state, level, pos, box) -> false)
	));
	public static final RegistryObject<BlockEntityType<PixelBlockEntity>> BLOCK_ENTITY = BLOCK_ENTITIES.register(
		"pixels", () -> new BlockEntityType<>(PixelBlockEntity::new, Set.of(BLOCK.get()))
	);

	private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ShrinkBeyond.ID);
	public static final RegistryObject<EntityType<FallingPixels>> FALLING = ENTITIES.register("falling_pixels", () -> EntityType.Builder
		.<FallingPixels>of(FallingPixels::new, MobCategory.MISC).sized(0.98F, 0.98F).clientTrackingRange(10).updateInterval(20).build(ENTITIES.key("falling_pixels")));

	private Pixels() {
	}

	public static void register(BusGroup group) {
		BLOCKS.register(group);
		BLOCK_ENTITIES.register(group);
		ENTITIES.register(group);
	}

	/** What a block of pixels behaves like, see {@link PixelGrid#material}. Air for anything else. */
	public static BlockState material(BlockGetter level, BlockPos pos) {
		return level.getBlockEntity(pos) instanceof PixelBlockEntity pixels ? pixels.grid().material() : Blocks.AIR.defaultBlockState();
	}

	/** What is here, or was before tiny players dug into it. */
	public static BlockState before(BlockGetter level, BlockPos pos, BlockState state) {
		return state.getBlock() instanceof PixelBlock && level.getBlockEntity(pos) instanceof PixelBlockEntity pixels ? pixels.grid().origin() : state;
	}

	/** Mobs appear on a dug block that is still mostly there, top and all, if they would on what it is made of. */
	public static boolean canSpawnOn(BlockGetter level, BlockPos pos, EntityType<?> type) {
		return level.getBlockEntity(pos) instanceof PixelBlockEntity pixels && pixels.grid().isMostlyThere() && pixels.grid().hasTop()
			&& pixels.grid().material().isValidSpawn(level, pos, type);
	}

	/** Whether this is a dug block that light did not get through before, and at least half of it is left. */
	public static boolean isStillSolid(BlockGetter level, BlockPos pos, BlockState state) {
		return state.getBlock() instanceof PixelBlock && level.getBlockEntity(pos) instanceof PixelBlockEntity pixels
			&& pixels.grid().isMostlyItself() && pixels.grid().material().getLightEmission() == 0 && pixels.grid().material().isSolidRender();
	}

	private static boolean conducts(BlockGetter level, BlockPos pos) {
		return level.getBlockEntity(pos) instanceof PixelBlockEntity pixels && pixels.grid().isMostlyThere()
			&& pixels.grid().material().isRedstoneConductor(level, pos);
	}

	/** What leaves see when they look for a log: a dug trunk still holds them, and dug leaves still pass it on. */
	public static BlockState asLeavesSee(BlockGetter level, BlockPos pos, BlockState state) {
		if (!(state.getBlock() instanceof PixelBlock) || !(level.getBlockEntity(pos) instanceof PixelBlockEntity pixels)) {
			return state;
		}
		BlockState material = pixels.grid().material();
		if (material.is(BlockTags.LOGS)) {
			return material;
		}
		return material.getBlock() instanceof LeavesBlock && pixels.grid().isMostlyThere()
			? material.setValue(LeavesBlock.DISTANCE, pixels.leafDistance())
			: state;
	}

	/** Whether this kind of block can be taken apart into pixels. */
	public static boolean isMaterial(BlockState state) {
		return isSimple(state) && (state.is(SHAPED)
			|| Block.isShapeFullBlock(state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO))
				&& !state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty());
	}

	/**
	 * Whether tiny players can place this as a little block. Redstone and plants work, but most other things that do more
	 * than stand there cannot be tiny yet.
	 */
	public static boolean canBuildWith(BlockState state) {
		return state.is(Blocks.FURNACE)
			|| state.is(Blocks.SMOKER)
			|| state.is(Blocks.BLAST_FURNACE)
			|| state.is(Blocks.ENCHANTING_TABLE)
			|| state.is(Blocks.BREWING_STAND)
			|| state.is(Blocks.CAMPFIRE)
			|| state.is(Blocks.SOUL_CAMPFIRE)
			// These keep what is in them, like the furnace does.
			|| state.is(Blocks.DISPENSER)
			|| state.is(Blocks.DROPPER)
			|| state.is(Blocks.HOPPER)
			// Chests, barrels and shulker boxes keep what is in them too.
			|| LittleStores.isStore(state)
			// A jukebox keeps its disc.
			|| state.is(Blocks.JUKEBOX)
			// Crafters craft.
			|| state.is(Blocks.CRAFTER)
			// Signs keep what is written on them.
			|| LittleSigns.isOne(state)
			// Sculk sensors listen.
			|| state.is(Blocks.SCULK_SENSOR)
			|| state.is(Blocks.CALIBRATED_SCULK_SENSOR)
			// Bells ring.
			|| state.is(Blocks.BELL)
			// Banners, heads, pots, hives, lecterns and bookshelves keep what makes them what they are.
			|| LittleKeepsakes.canBuild(state)
			// And beds can be slept in.
			|| state.getBlock() instanceof AbstractBedBlock
			// These two keep a little something of their own, which the hidden world looks after.
			|| state.is(Blocks.COMPARATOR)
			|| state.is(Blocks.DAYLIGHT_DETECTOR)
			// The tag keeps big pistons whole, but little ones work.
			|| state.is(Blocks.PISTON)
			|| state.is(Blocks.STICKY_PISTON)
			// These go into little water, see LittleBlocks.putUp.
			|| state.is(Blocks.KELP)
			|| state.is(Blocks.SEAGRASS)
			|| isMaterial(state)
			|| isSimple(state) && (!state.isSignalSource() || Working.isWired(state));
	}

	private static boolean isSimple(BlockState state) {
		return !state.isAir()
			&& !(state.getBlock() instanceof PixelBlock)
			&& state.getFluidState().isEmpty()
			&& !state.hasBlockEntity()
			&& state.getRenderShape() == RenderShape.MODEL
			&& state.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) >= 0.0F
			&& !state.is(PROTECTED);
	}

	/** The pixels at this spot, or null when the block there cannot be changed by tiny players. */
	@Nullable
	public static PixelGrid read(BlockGetter level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (level.getBlockEntity(pos) instanceof PixelBlockEntity pixels) {
			return pixels.grid();
		}
		if (isMaterial(state)) {
			PixelGrid holes = TinyShapes.pixels(state);
			return holes != null ? holes : PixelGrid.of(state, state.getShape(level, pos), pos, Pebbles.has(state) ? openSides(level, pos) : Pebbles.ALL_SIDES);
		}
		return state.canBeReplaced() && state.getFluidState().isEmpty() ? PixelGrid.EMPTY : null;
	}

	/**
	 * The sides of a block with no other block against them, one bit a direction. Holes that tiny players dug into the next
	 * block do not count, or which side that is would change while they dig.
	 */
	private static int openSides(BlockGetter level, BlockPos pos) {
		int open = 0;
		for (Direction side : Direction.values()) {
			BlockPos next = pos.relative(side);
			if ((!(level instanceof LevelReader reader) || reader.hasChunkAt(next)) && isOpen(level, next, side.getOpposite())) {
				open |= 1 << side.ordinal();
			}
		}
		return open;
	}

	/** Whether this block leaves what is on this side of it in the open, and did so before tiny players dug into it. */
	public static boolean isOpen(BlockGetter level, BlockPos pos, Direction side) {
		if (level.getBlockEntity(pos) instanceof PixelBlockEntity pixels) {
			return pixels.grid().origin().isAir();
		}
		BlockState state = level.getBlockState(pos);
		return !state.canOcclude() || !Block.isFaceFull(state.getOcclusionShape(), side);
	}

	/** Puts pixels in the world, as a normal block again when they form exactly that. */
	public static void write(Level level, BlockPos pos, PixelGrid grid) {
		BlockState whole = grid.count() == 0 ? Blocks.AIR.defaultBlockState() : grid.wholeBlock(pos);
		if (whole != null) {
			level.setBlock(pos, whole, Block.UPDATE_ALL);
			return;
		}

		BlockState state = BLOCK.get().stateFor(grid);
		if (level.getBlockState(pos) != state) {
			// Neighbours are told below, after the pixels are in. Otherwise plants on top would think the ground is gone.
			level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
		if (level.getBlockEntity(pos) instanceof PixelBlockEntity pixels) {
			pixels.setGrid(grid);
		}
		if (!level.isClientSide()) {
			level.updateNeighborsAt(pos, BLOCK.get());
			state.updateNeighbourShapes(level, pos, Block.UPDATE_ALL);
		}
	}

	/** What this block is made of under its top layer. */
	public static BlockState below(BlockState state) {
		Block below = BELOW_THE_TOP.get(state.getBlock());
		return below == null ? state : below.defaultBlockState();
	}

	/** For rules that only know normal blocks: sees a pixel block as the material it is mostly made of. */
	public static BlockState mainMaterial(BlockGetter level, BlockPos pos, BlockState state) {
		return state.getBlock() instanceof PixelBlock && level.getBlockEntity(pos) instanceof PixelBlockEntity pixels && pixels.grid().count() > 0
			? pixels.grid().mainMaterial()
			: state;
	}
}
