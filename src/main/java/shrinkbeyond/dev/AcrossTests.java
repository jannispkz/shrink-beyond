package shrinkbeyond.dev;

import static shrinkbeyond.dev.Testing.EMPTY;

import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.CopperBulbBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.little.LittleCart;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.LittleContainer;
import shrinkbeyond.play.TinyFurnace;
import shrinkbeyond.play.TinyItem;

/** Big machines working on little things next to them, and little ones on big blocks. */
@GameTestNamespace(ShrinkBeyond.ID)
public class AcrossTests {
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	private static final BlockPos WEST = BLOCK.west();
	private static final BlockPos EAST = BLOCK.east();
	private static final int TIMEOUT = 1200;

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static BlockPos first(GameTestHelper helper, BlockPos block) {
		BlockPos origin = helper.absolutePos(block);
		return new BlockPos(origin.getX() * 16, origin.getY() * 16, origin.getZ() * 16);
	}

	private static void build(GameTestHelper helper, int x, int y, int z, BlockState state) {
		set(helper, x, y, z, Pixel.built(state));
	}

	private static void set(GameTestHelper helper, int x, int y, int z, Pixel pixel) {
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		pixels.set(first(helper, BLOCK).offset(x, y, z), pixel);
		pixels.updateNeighbours();
		helper.assertTrue(pixels.write(), "could not build");
	}

	private static BlockState at(GameTestHelper helper, int x, int y, int z) {
		return Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).pixel(PixelGrid.index(x, y, z)).state();
	}

	private static PixelBlockEntity pixels(GameTestHelper helper) {
		return (PixelBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(BLOCK));
	}

	private static LittleContainer inside(GameTestHelper helper, int x, int y, int z) {
		return pixels(helper).container(PixelGrid.index(x, y, z));
	}

	private static TinyFurnace furnace(GameTestHelper helper, int x, int y, int z) {
		return pixels(helper).furnace(PixelGrid.index(x, y, z));
	}

	private static ItemStack tiny(Item item, int count) {
		return TinyItem.shrink(new ItemStack(item, count));
	}

	private static boolean isTiny(ItemStack stack, Item item, int count) {
		return TinyItem.isTiny(stack) && TinyItem.grow(stack).is(item) && stack.getCount() == count;
	}

	private static List<ItemEntity> items(GameTestHelper helper) {
		return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(2.0));
	}

	private static BlockState facing(Block block, Direction way) {
		return block.defaultBlockState().setValue(DispenserBlock.FACING, way);
	}

	private static BlockState hopper(Direction way) {
		return Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, way);
	}

	/** Puts a big dropper or dispenser somewhere with one thing in it. */
	private static DispenserBlockEntity loaded(GameTestHelper helper, BlockPos at, Block block, Direction way, ItemStack stack) {
		helper.setBlock(at, facing(block, way));
		DispenserBlockEntity entity = helper.getBlockEntity(at, DispenserBlockEntity.class);
		entity.setItem(0, stack);
		return entity;
	}

	/** Powers whatever stands at this spot from above. */
	private static void power(GameTestHelper helper, BlockPos at) {
		helper.setBlock(at.above(), Blocks.REDSTONE_BLOCK);
	}

	// Big hoppers and droppers

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void bigHopperFeedsLittleContainersFromAbove(GameTestHelper helper) {
		floor(helper);
		build(helper, 7, 15, 7, facing(Blocks.DROPPER, Direction.UP));
		helper.setBlock(BLOCK.above(), hopper(Direction.DOWN));
		HopperBlockEntity big = helper.getBlockEntity(BLOCK.above(), HopperBlockEntity.class);
		big.setItem(0, tiny(Items.STICK, 2));
		big.setItem(1, new ItemStack(Items.STICK));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(isTiny(inside(helper, 7, 15, 7).getItem(0), Items.STICK, 2), "sticks not in the little dropper"))
			.thenIdle(20)
			.thenExecute(() -> helper.assertTrue(big.getItem(1).is(Items.STICK), "a big stick went in somewhere"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void bigHopperFeedsLittleContainersFromTheSide(GameTestHelper helper) {
		floor(helper);
		build(helper, 0, 0, 8, facing(Blocks.DROPPER, Direction.UP));
		helper.setBlock(WEST, hopper(Direction.EAST));
		helper.getBlockEntity(WEST, HopperBlockEntity.class).setItem(0, tiny(Items.STICK, 1));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(isTiny(inside(helper, 0, 0, 8).getItem(0), Items.STICK, 1), "no stick in the little dropper"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void bigDropperFeedsLittleContainers(GameTestHelper helper) {
		floor(helper);
		build(helper, 0, 0, 8, facing(Blocks.DROPPER, Direction.UP));
		DispenserBlockEntity dropper = loaded(helper, WEST, Blocks.DROPPER, Direction.EAST, tiny(Items.STICK, 1));
		power(helper, WEST);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(isTiny(inside(helper, 0, 0, 8).getItem(0), Items.STICK, 1), "no stick in the little dropper"))
			.thenExecute(() -> {
				helper.assertTrue(dropper.isEmpty(), "still in the big one");
				helper.assertTrue(items(helper).isEmpty(), "spat one out too");
				// A big stick does not fit in there, so it comes out as it would have before.
				helper.setBlock(WEST.above(), Blocks.AIR);
				dropper.setItem(0, new ItemStack(Items.STICK));
			})
			.thenIdle(10)
			.thenExecute(() -> power(helper, WEST))
			.thenWaitUntil(() -> helper.assertTrue(
				items(helper).stream().anyMatch(item -> item.getItem().is(Items.STICK)), "the big stick did not come out"
			))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleContainersAwayFromTheSideAreNotFed(GameTestHelper helper) {
		floor(helper);
		build(helper, 8, 0, 8, facing(Blocks.DROPPER, Direction.UP));
		loaded(helper, WEST, Blocks.DROPPER, Direction.EAST, tiny(Items.STICK, 1));
		power(helper, WEST);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(items(helper).stream().anyMatch(item -> TinyItem.isTiny(item.getItem())), "nothing came out"))
			.thenExecute(() -> helper.assertTrue(inside(helper, 8, 0, 8).isEmpty(), "reached into the middle of the block"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void bigDroppersFeedALittleFurnace(GameTestHelper helper) {
		floor(helper);
		build(helper, 0, 15, 8, Blocks.FURNACE.defaultBlockState());
		loaded(helper, BLOCK.above(), Blocks.DROPPER, Direction.DOWN, tiny(Items.RAW_IRON, 1));
		loaded(helper, WEST, Blocks.DROPPER, Direction.EAST, tiny(Items.STICK, 1));
		power(helper, BLOCK.above());
		helper.setBlock(WEST.north(), Blocks.REDSTONE_BLOCK);
		helper.startSequence()
			.thenWaitUntil(() -> {
				TinyFurnace furnace = furnace(helper, 0, 15, 8);
				boolean smelting = !furnace.getItem(0).isEmpty() || !furnace.getItem(2).isEmpty();
				helper.assertTrue(smelting, "nothing to smelt came in from above");
				helper.assertTrue(isTiny(furnace.getItem(1), Items.STICK, 1) || furnace.isLit(), "no fuel came in from the side");
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void bigHopperTakesFromLittleContainersAboveAndStillPicksUp(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK.below(), hopper(Direction.DOWN));
		HopperBlockEntity big = helper.getBlockEntity(BLOCK.below(), HopperBlockEntity.class);
		build(helper, 7, 0, 7, facing(Blocks.DROPPER, Direction.UP));
		inside(helper, 7, 0, 7).setItem(0, tiny(Items.STICK, 2));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(isTiny(big.getItem(0), Items.STICK, 2), "did not take the sticks"))
			.thenExecute(() -> {
				big.clearContent();
				Vec3 spot = helper.absoluteVec(Testing.pixel(BLOCK, 3, 1, 3));
				helper.getLevel().addFreshEntity(new ItemEntity(helper.getLevel(), spot.x, spot.y, spot.z, new ItemStack(Items.APPLE), 0, 0, 0));
			})
			.thenWaitUntil(() -> helper.assertTrue(big.getItem(0).is(Items.APPLE), "no longer picks up what lies in it"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void bigHopperFeedsALittleChestCart(GameTestHelper helper) {
		floor(helper);
		build(helper, 0, 0, 8, Blocks.RAIL.defaultBlockState());
		helper.assertTrue(LittleCart.place(helper.getLevel(), first(helper, BLOCK).offset(0, 0, 8), LittleCart.Kind.CHEST), "no cart");
		helper.setBlock(WEST, hopper(Direction.EAST));
		HopperBlockEntity big = helper.getBlockEntity(WEST, HopperBlockEntity.class);
		helper.startSequence()
			.thenIdle(2)
			.thenExecute(() -> big.setItem(0, tiny(Items.STICK, 1)))
			.thenWaitUntil(() -> {
				List<LittleCart> carts = helper.getLevel().getEntitiesOfClass(LittleCart.class, new AABB(helper.absolutePos(BLOCK)));
				helper.assertTrue(!carts.isEmpty() && isTiny(carts.getFirst().container().getItem(0), Items.STICK, 1), "nothing in the cart");
			})
			.thenSucceed();
	}

	// Comparators

	private static int output(GameTestHelper helper, BlockPos comparator) {
		return helper.getBlockEntity(comparator, ComparatorBlockEntity.class).getOutputSignal();
	}

	/** A big comparator east of the block, reading it, with a lamp behind. */
	private static void reader(GameTestHelper helper) {
		helper.setBlock(EAST, Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.WEST));
		helper.setBlock(EAST.east(), Blocks.REDSTONE_LAMP);
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void bigComparatorReadsALittleContainer(GameTestHelper helper) {
		floor(helper);
		build(helper, 15, 0, 8, facing(Blocks.DROPPER, Direction.UP));
		reader(helper);
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				helper.assertFalse(helper.getBlockState(EAST.east()).getValue(RedstoneLampBlock.LIT), "lit by an empty one");
				inside(helper, 15, 0, 8).setItem(0, tiny(Items.STICK, 64));
				inside(helper, 15, 0, 8).setItem(1, tiny(Items.STICK, 64));
			})
			.thenWaitUntil(() -> helper.assertTrue(helper.getBlockState(EAST.east()).getValue(RedstoneLampBlock.LIT), "lamp dark"))
			.thenExecute(() -> helper.assertValueEqual(
				output(helper, EAST), AbstractContainerMenu.getRedstoneSignalFromContainer(inside(helper, 15, 0, 8)), "signal"
			))
			.thenExecute(() -> inside(helper, 15, 0, 8).clearContent())
			.thenExecute(() -> inside(helper, 15, 0, 8).setChanged())
			.thenWaitUntil(() -> helper.assertFalse(helper.getBlockState(EAST.east()).getValue(RedstoneLampBlock.LIT), "lamp stays on"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void bigComparatorReadsALittleFurnace(GameTestHelper helper) {
		floor(helper);
		build(helper, 15, 0, 8, Blocks.FURNACE.defaultBlockState());
		reader(helper);
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> furnace(helper, 15, 0, 8).setItem(2, tiny(Items.IRON_INGOT, 64)))
			.thenWaitUntil(() -> helper.assertValueEqual(output(helper, EAST), 5, "signal of one full slot of three"))
			.thenSucceed();
	}

	/** Little redstone dust, comparator and lamp in a row, the comparator reading east. */
	private static void littleReader(GameTestHelper helper, int x) {
		build(helper, x, 0, 8, Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.EAST));
		build(helper, x - 1, 0, 8, Blocks.REDSTONE_LAMP.defaultBlockState());
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleComparatorReadsABigChest(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(EAST, Blocks.CHEST);
		ChestBlockEntity chest = helper.getBlockEntity(EAST, ChestBlockEntity.class);
		littleReader(helper, 15);
		helper.startSequence()
			.thenIdle(20)
			.thenExecute(() -> {
				helper.assertFalse(at(helper, 14, 0, 8).getValue(RedstoneLampBlock.LIT), "lit by an empty chest");
				chest.setItem(0, new ItemStack(Items.STICK, 64));
			})
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 14, 0, 8).getValue(RedstoneLampBlock.LIT), "lamp dark"))
			.thenExecute(() -> chest.removeItem(0, 64))
			.thenWaitUntil(() -> helper.assertFalse(at(helper, 14, 0, 8).getValue(RedstoneLampBlock.LIT), "lamp stays on"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleComparatorReadsAFullBigChestThroughALittleBlock(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(EAST, Blocks.CHEST);
		ChestBlockEntity chest = helper.getBlockEntity(EAST, ChestBlockEntity.class);
		chest.setItem(0, new ItemStack(Items.STICK, 64));
		build(helper, 15, 0, 8, Blocks.STONE.defaultBlockState());
		littleReader(helper, 14);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 13, 0, 8).getValue(RedstoneLampBlock.LIT), "lamp dark"))
			.thenExecute(() -> chest.removeItem(0, 64))
			.thenWaitUntil(() -> helper.assertFalse(at(helper, 13, 0, 8).getValue(RedstoneLampBlock.LIT), "lamp stays on"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleComparatorReadsALittleFurnace(GameTestHelper helper) {
		floor(helper);
		build(helper, 10, 0, 8, Blocks.FURNACE.defaultBlockState());
		littleReader(helper, 9);
		helper.startSequence()
			.thenIdle(20)
			.thenExecute(() -> {
				helper.assertFalse(at(helper, 8, 0, 8).getValue(RedstoneLampBlock.LIT), "lit by an empty furnace");
				furnace(helper, 10, 0, 8).setItem(2, tiny(Items.IRON_INGOT, 1));
			})
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 8, 0, 8).getValue(RedstoneLampBlock.LIT), "lamp dark"))
			.thenExecute(() -> furnace(helper, 10, 0, 8).removeItem(2, 1))
			.thenExecute(() -> furnace(helper, 10, 0, 8).setChanged())
			.thenWaitUntil(() -> helper.assertFalse(at(helper, 8, 0, 8).getValue(RedstoneLampBlock.LIT), "lamp stays on"))
			.thenSucceed();
	}

	// Big dispensers

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void bigDispenserPoursAndScoopsADrop(GameTestHelper helper) {
		floor(helper);
		DispenserBlockEntity dispenser = loaded(helper, WEST, Blocks.DISPENSER, Direction.EAST, tiny(Items.WATER_BUCKET, 1));
		power(helper, WEST);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(isTiny(dispenser.getItem(0), Items.BUCKET, 1), "bucket still full"))
			.thenExecute(() -> {
				helper.assertTrue(helper.getBlockState(BLOCK).is(Pixels.BLOCK.get()), "poured a big block of " + helper.getBlockState(BLOCK));
				helper.assertTrue(at(helper, 0, 7, 7).is(Blocks.WATER), "no drop in front");
				helper.assertTrue(items(helper).isEmpty(), "spat something out");
				helper.setBlock(WEST.above(), Blocks.AIR);
			})
			.thenIdle(10)
			.thenExecute(() -> power(helper, WEST))
			.thenWaitUntil(() -> helper.assertTrue(isTiny(dispenser.getItem(0), Items.WATER_BUCKET, 1), "bucket still empty"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void bigDispenserBoneMealsALittleCrop(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, 0, 8, Blocks.FARMLAND.defaultBlockState());
		build(helper, 4, 1, 8, Blocks.WHEAT.defaultBlockState());
		DispenserBlockEntity dispenser = loaded(helper, WEST, Blocks.DISPENSER, Direction.EAST, tiny(Items.BONE_MEAL, 1));
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> power(helper, WEST))
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 4, 1, 8).getValue(CropBlock.AGE) > 0, "wheat did not grow"))
			.thenExecute(() -> helper.assertTrue(dispenser.isEmpty(), "bone meal not used up"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void bigDispenserBoneMealsWhatIsLeftOfGrass(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.GRASS_BLOCK);
		set(helper, 0, 15, 8, Pixel.AIR);
		DispenserBlockEntity dispenser = loaded(helper, WEST, Blocks.DISPENSER, Direction.EAST, tiny(Items.BONE_MEAL, 1));
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> power(helper, WEST))
			.thenWaitUntil(() -> helper.assertTrue(dispenser.isEmpty(), "bone meal not used up"))
			.thenExecute(() -> helper.assertTrue(helper.getBlockState(BLOCK.above()).is(Pixels.BLOCK.get()), "nothing grew"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void bigDispenserBoneMealsNetherrackUnderATorch(GameTestHelper helper) {
		floor(helper);
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		BlockPos origin = helper.absolutePos(BLOCK);
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				BlockPos at = new BlockPos(origin.getX() * 16 + x, origin.getY() * 16, origin.getZ() * 16 + z);
				pixels.set(at, Pixel.natural((x < 8 ? Blocks.NETHERRACK : Blocks.CRIMSON_NYLIUM).defaultBlockState()));
				pixels.set(at.above(), Pixel.built(Blocks.TORCH.defaultBlockState()));
			}
		}
		helper.assertTrue(pixels.write(), "could not build");
		DispenserBlockEntity dispenser = loaded(helper, WEST, Blocks.DISPENSER, Direction.EAST, tiny(Items.BONE_MEAL, 1));
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> power(helper, WEST))
			.thenWaitUntil(() -> helper.assertTrue(dispenser.isEmpty(), "bone meal not used up"))
			.thenExecute(() -> {
				PixelGrid grid = Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK));
				helper.assertTrue(IntStream.range(0, 256).anyMatch(i -> (i & 15) < 8 && grid.get(i).is(Blocks.CRIMSON_NYLIUM)), "nothing spread");
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void bigDispenserBoneMealsLittleRootedDirt(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, 4, 8, Blocks.ROOTED_DIRT.defaultBlockState());
		DispenserBlockEntity dispenser = loaded(helper, WEST, Blocks.DISPENSER, Direction.EAST, tiny(Items.BONE_MEAL, 1));
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> power(helper, WEST))
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 4, 3, 8).is(Blocks.HANGING_ROOTS), "no roots"))
			.thenExecute(() -> helper.assertTrue(dispenser.isEmpty(), "bone meal not used up"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void bigDispenserLightsLittleTnt(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, 0, 8, Blocks.TNT.defaultBlockState());
		DispenserBlockEntity dispenser = loaded(helper, WEST, Blocks.DISPENSER, Direction.EAST, tiny(Items.FLINT_AND_STEEL, 1));
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> power(helper, WEST))
			.thenWaitUntil(() -> helper.assertFalse(at(helper, 4, 0, 8).is(Blocks.TNT), "still not lit"))
			.thenExecute(() -> {
				helper.assertValueEqual(dispenser.getItem(0).getDamageValue(), 1, "wear on the flint and steel");
				helper.assertTrue(helper.getBlockState(BLOCK).getBlock() != Blocks.FIRE, "made a big fire");
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void bigDispenserSetsOutALittleCart(GameTestHelper helper) {
		floor(helper);
		build(helper, 0, 0, 3, Blocks.RAIL.defaultBlockState());
		DispenserBlockEntity dispenser = loaded(helper, WEST, Blocks.DISPENSER, Direction.EAST, tiny(Items.CHEST_MINECART, 1));
		power(helper, WEST);
		helper.startSequence()
			.thenWaitUntil(() -> {
				List<LittleCart> carts = helper.getLevel().getEntitiesOfClass(LittleCart.class, new AABB(helper.absolutePos(BLOCK)));
				helper.assertTrue(carts.size() == 1 && carts.getFirst().kind() == LittleCart.Kind.CHEST, "no little chest cart");
			})
			.thenExecute(() -> helper.assertTrue(dispenser.isEmpty(), "cart not used up"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void bigDispenserPrimesTinyTnt(GameTestHelper helper) {
		floor(helper);
		DispenserBlockEntity dispenser = loaded(helper, WEST, Blocks.DISPENSER, Direction.EAST, tiny(Items.TNT, 1));
		power(helper, WEST);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(dispenser.isEmpty(), "TNT not used"))
			// It falls and blows a little hole in the floor, which is all it is big enough for.
			.thenWaitUntil(() -> {
				PixelGrid floor = Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK.below()));
				helper.assertTrue(floor.count() < PixelGrid.VOLUME, "no hole in the floor");
				helper.assertTrue(floor.count() > PixelGrid.VOLUME / 2, "the floor is mostly gone: " + floor.count());
			})
			.thenWaitUntil(() -> helper.assertFalse(Circuits.runs(helper.getLevel(), helper.absolutePos(BLOCK)), "still looked after"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void bigCrafterMakesTinyThings(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.CRAFTER);
		CrafterBlockEntity crafter = helper.getBlockEntity(BLOCK, CrafterBlockEntity.class);
		Item[] cake = {
			Items.MILK_BUCKET, Items.MILK_BUCKET, Items.MILK_BUCKET,
			Items.SUGAR, Items.EGG, Items.SUGAR,
			Items.WHEAT, Items.WHEAT, Items.WHEAT
		};
		for (int slot = 0; slot < cake.length; slot++) {
			crafter.setItem(slot, tiny(cake[slot], 1));
		}
		ServerPlayer player = Testing.survivor(helper, Testing.pixel(BLOCK, 8, 16, 8), Items.AIR);
		ItemStack shown = crafter.createMenu(1, player.getInventory(), player).getSlot(45).getItem();
		helper.assertTrue(isTiny(shown, Items.CAKE, 1), "screen shows " + shown);
		power(helper, BLOCK);
		helper.startSequence()
			.thenWaitUntil(() -> {
				List<ItemStack> out = items(helper).stream().map(ItemEntity::getItem).toList();
				helper.assertTrue(out.stream().anyMatch(stack -> isTiny(stack, Items.CAKE, 1)), "no tiny cake in " + out);
				int buckets = out.stream().filter(stack -> TinyItem.isTiny(stack) && TinyItem.grow(stack).is(Items.BUCKET)).mapToInt(ItemStack::getCount).sum();
				helper.assertValueEqual(buckets, 3, "tiny buckets left over");
				helper.assertTrue(out.stream().allMatch(TinyItem::isTiny), "something big came out: " + out);
			})
			.thenSucceed();
	}

	/** As with a normal chest: the things go along, and nothing is left behind. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void movingABuildByCommandDoublesNothing(GameTestHelper helper) {
		floor(helper);
		build(helper, 7, 0, 7, Blocks.CHEST.defaultBlockState());
		inside(helper, 7, 0, 7).setItem(0, tiny(Items.STICK, 2));
		BlockPos from = helper.absolutePos(BLOCK);
		BlockPos to = helper.absolutePos(EAST);
		String there = " " + from.getX() + " " + from.getY() + " " + from.getZ();
		helper.getLevel().getServer().getCommands().performPrefixedCommand(
			helper.getLevel().getServer().createCommandSourceStack().withLevel(helper.getLevel()).withSuppressedOutput(),
			"clone" + there + there + " " + to.getX() + " " + to.getY() + " " + to.getZ() + " replace move"
		);
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> {
				helper.assertBlockPresent(Blocks.AIR, BLOCK);
				helper.assertTrue(helper.getLevel().getBlockEntity(to) instanceof PixelBlockEntity moved
					&& isTiny(moved.container(PixelGrid.index(7, 0, 7)).getItem(0), Items.STICK, 2), "the sticks did not go along");
				helper.assertTrue(items(helper).isEmpty(), "left behind: " + items(helper));
			})
			.thenSucceed();
	}

	/** World edits empty a block and fill it anew, and it is still the same one. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aBlockThatIsFilledAnewStillSpills(GameTestHelper helper) {
		floor(helper);
		build(helper, 7, 0, 7, Blocks.CHEST.defaultBlockState());
		inside(helper, 7, 0, 7).setItem(0, tiny(Items.STICK, 2));
		PixelBlockEntity pixels = helper.getBlockEntity(BLOCK, PixelBlockEntity.class);
		CompoundTag saved = pixels.saveWithoutMetadata(helper.getLevel().registryAccess());
		pixels.clearContent();
		pixels.loadWithComponents(Testing.read(helper, saved));
		helper.getLevel().destroyBlock(helper.absolutePos(BLOCK), true);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(items(helper).stream().anyMatch(item -> isTiny(item.getItem(), Items.STICK, 2)), "the sticks are gone: " + items(helper)))
			.thenSucceed();
	}

	/** The game does not draw what is outside of this, and a sign in the corner of a thin floor is nothing to bump into. */
	@GameTest(structure = EMPTY)
	public static void theWholeBlockIsDrawn(GameTestHelper helper) {
		build(helper, 7, 0, 7, Blocks.STONE.defaultBlockState());
		AABB drawn = helper.getBlockEntity(BLOCK, BlockEntity.class).getRenderBoundingBox();
		helper.assertTrue(drawn.contains(helper.absoluteVec(Vec3.atLowerCornerOf(BLOCK).add(0.01, 0.99, 0.01))), "only " + drawn);
		helper.succeed();
	}

	// Observers and buttons

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleObserverSeesBigBlocksChange(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(EAST, Blocks.REDSTONE_LAMP);
		build(helper, 15, 0, 8, Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING, Direction.EAST));
		// Every pulse turns a copper bulb over, so none of them is missed.
		build(helper, 14, 0, 8, Blocks.COPPER_BULB.weathering().unaffected().defaultBlockState());
		boolean[] lit = new boolean[1];
		Runnable remember = () -> lit[0] = at(helper, 14, 0, 8).getValue(CopperBulbBlock.LIT);
		Runnable turned = () -> helper.assertTrue(at(helper, 14, 0, 8).getValue(CopperBulbBlock.LIT) != lit[0], "the observer saw nothing");
		helper.startSequence()
			.thenIdle(30)
			.thenExecute(remember)
			.thenIdle(20)
			.thenExecute(() -> helper.assertTrue(at(helper, 14, 0, 8).getValue(CopperBulbBlock.LIT) == lit[0], "it goes on its own"))
			.thenExecute(() -> helper.setBlock(EAST, Blocks.REDSTONE_LAMP.defaultBlockState().setValue(RedstoneLampBlock.LIT, true)))
			.thenWaitUntil(turned)
			.thenExecute(() -> {
				helper.setBlock(EAST.below(), Blocks.FARMLAND);
				helper.setBlock(EAST, Blocks.WHEAT);
			})
			.thenIdle(30)
			.thenExecute(remember)
			.thenExecute(() -> helper.setBlock(EAST, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 4)))
			.thenWaitUntil(turned)
			.thenExecute(() -> {
				helper.setBlock(EAST.below(), Blocks.STONE);
				helper.setBlock(EAST, Blocks.FURNACE);
			})
			.thenIdle(30)
			.thenExecute(remember)
			.thenExecute(() -> helper.setBlock(EAST, Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.LIT, true)))
			.thenWaitUntil(turned)
			.thenSucceed();
	}

	/** In the hidden world a little furnace looks the same whether it burns or not. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleObserverSeesALittleFurnaceBurn(GameTestHelper helper) {
		floor(helper);
		build(helper, 9, 0, 8, Blocks.FURNACE.defaultBlockState());
		build(helper, 10, 0, 8, Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING, Direction.WEST));
		build(helper, 11, 0, 8, Blocks.COPPER_BULB.weathering().unaffected().defaultBlockState());
		boolean[] lit = new boolean[1];
		Runnable remember = () -> lit[0] = at(helper, 11, 0, 8).getValue(CopperBulbBlock.LIT);
		Runnable turned = () -> helper.assertTrue(at(helper, 11, 0, 8).getValue(CopperBulbBlock.LIT) != lit[0], "the observer saw nothing");
		helper.startSequence()
			.thenIdle(30)
			.thenExecute(remember)
			.thenExecute(() -> build(helper, 9, 0, 8, Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.LIT, true)))
			.thenWaitUntil(turned)
			.thenIdle(20)
			.thenExecute(remember)
			.thenIdle(20)
			.thenExecute(() -> helper.assertTrue(at(helper, 11, 0, 8).getValue(CopperBulbBlock.LIT) == lit[0], "it goes on its own"))
			.thenExecute(() -> build(helper, 9, 0, 8, Blocks.FURNACE.defaultBlockState()))
			.thenWaitUntil(turned)
			.thenSucceed();
	}

	/** The furnace alone in its block, which nothing little runs in, and the observer in the next one. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleObserverSeesALittleFurnaceInTheNextBlock(GameTestHelper helper) {
		floor(helper);
		build(helper, 16, 0, 8, Blocks.FURNACE.defaultBlockState());
		build(helper, 15, 0, 8, Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING, Direction.EAST));
		build(helper, 14, 0, 8, Blocks.COPPER_BULB.weathering().unaffected().defaultBlockState());
		boolean[] lit = new boolean[1];
		helper.startSequence()
			.thenIdle(30)
			.thenExecute(() -> lit[0] = at(helper, 14, 0, 8).getValue(CopperBulbBlock.LIT))
			.thenExecute(() -> build(helper, 16, 0, 8, Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.LIT, true)))
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 14, 0, 8).getValue(CopperBulbBlock.LIT) != lit[0], "the observer saw nothing"))
			.thenSucceed();
	}

	/** It reads the barrel, however empty that is, and not what is behind it. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleComparatorDoesNotReadThroughABarrel(GameTestHelper helper) {
		floor(helper);
		build(helper, 10, 0, 8, Blocks.FURNACE.defaultBlockState());
		furnace(helper, 10, 0, 8).setItem(0, tiny(Items.RAW_IRON, 64));
		build(helper, 8, 0, 8, Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.EAST));
		build(helper, 9, 0, 8, Blocks.STONE.defaultBlockState());
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 8, 0, 8).getValue(ComparatorBlock.POWERED), "does not read through stone"))
			.thenExecute(() -> build(helper, 9, 0, 8, Blocks.BARREL.defaultBlockState()))
			.thenIdle(20)
			.thenExecute(() -> helper.assertFalse(at(helper, 8, 0, 8).getValue(ComparatorBlock.POWERED), "reads through the barrel"))
			.thenSucceed();
	}

	private static BlockState button(Block block, AttachFace face, Direction way) {
		return block.defaultBlockState()
			.setValue(FaceAttachedHorizontalDirectionalBlock.FACE, face)
			.setValue(FaceAttachedHorizontalDirectionalBlock.FACING, way);
	}

	private static Arrow dropArrow(GameTestHelper helper, double x, double z) {
		Vec3 above = helper.absoluteVec(Testing.pixel(BLOCK, x, 8, z));
		Arrow arrow = new Arrow(helper.getLevel(), above.x, above.y, above.z, new ItemStack(Items.ARROW), null);
		arrow.setDeltaMovement(0.0, -0.5, 0.0);
		helper.getLevel().addFreshEntity(arrow);
		return arrow;
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void arrowsPressLittleWoodenButtons(GameTestHelper helper) {
		floor(helper);
		build(helper, 3, 0, 8, button(Blocks.OAK_BUTTON, AttachFace.FLOOR, Direction.NORTH));
		build(helper, 12, 0, 8, button(Blocks.STONE_BUTTON, AttachFace.FLOOR, Direction.NORTH));
		Arrow[] arrow = new Arrow[1];
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				arrow[0] = dropArrow(helper, 3.5, 8.5);
				dropArrow(helper, 12.5, 8.5);
			})
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 3, 0, 8).getValue(ButtonBlock.POWERED), "wooden button not pressed"))
			// The arrow in it holds it down, longer than a push by hand would.
			.thenIdle(60)
			.thenExecute(() -> {
				helper.assertTrue(at(helper, 3, 0, 8).getValue(ButtonBlock.POWERED), "let go with the arrow still in it");
				helper.assertFalse(at(helper, 12, 0, 8).getValue(ButtonBlock.POWERED), "an arrow pressed a stone button");
				arrow[0].discard();
			})
			.thenWaitUntil(() -> helper.assertFalse(at(helper, 3, 0, 8).getValue(ButtonBlock.POWERED), "stays down"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleArrowsPressALittleButtonOnAWall(GameTestHelper helper) {
		floor(helper);
		build(helper, 5, 0, 8, facing(Blocks.DISPENSER, Direction.EAST));
		build(helper, 6, 0, 8, button(Blocks.OAK_BUTTON, AttachFace.WALL, Direction.WEST));
		build(helper, 7, 0, 8, Blocks.STONE.defaultBlockState());
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> inside(helper, 5, 0, 8).setItem(0, tiny(Items.ARROW, 1)))
			.thenExecute(() -> build(helper, 4, 0, 8, Blocks.REDSTONE_BLOCK.defaultBlockState()))
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 6, 0, 8).getValue(ButtonBlock.POWERED), "button not pressed"))
			.thenSucceed();
	}
}
