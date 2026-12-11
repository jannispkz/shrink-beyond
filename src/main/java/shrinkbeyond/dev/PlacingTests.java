package shrinkbeyond.dev;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BaseCoralWallFanBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.ScaffoldingBlock;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.circuit.Hidden;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;

/** What tiny players put down by hand, and what it costs them. */
@GameTestHolder(ShrinkBeyond.ID)
public class PlacingTests {
	private static final String EMPTY = Testing.EMPTY;
	/** The air above the floor. Pixels of the floor are at height -1 from here. */
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	private static final BlockPos FLOOR = BLOCK.below();
	private static final int TIMEOUT = 300;

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			helper.setBlock(new BlockPos(x, 1, 2), Blocks.STONE);
		}
	}

	/** Sets pixels, given as spots counted from the corner of the block above the floor. */
	private static void build(GameTestHelper helper, Object... at) {
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		BlockPos origin = helper.absolutePos(BLOCK);
		BlockPos first = new BlockPos(origin.getX() * 16, origin.getY() * 16, origin.getZ() * 16);
		for (int i = 0; i < at.length; i += 2) {
			pixels.set(first.offset((BlockPos) at[i]), at[i + 1] instanceof Pixel pixel ? pixel : Pixel.built((BlockState) at[i + 1]));
		}
		pixels.updateNeighbours();
		helper.assertTrue(pixels.write(), "could not build");
	}

	private static BlockState at(GameTestHelper helper, BlockPos block, int x, int y, int z) {
		return Pixels.read(helper.getLevel(), helper.absolutePos(block)).get(x, y, z);
	}

	private static ServerPlayer builder(GameTestHelper helper, double x) {
		return Testing.tiny(helper, Testing.pixel(BLOCK, x, 0, 5.5), Items.AIR);
	}

	/** Clicks the floor under this pixel, which puts something on it. */
	private static void onFloor(GameTestHelper helper, ServerPlayer player, double x, double z) {
		Testing.rightClick(player, Testing.hit(helper, FLOOR, Direction.UP, x + 0.5, 16, z + 0.5));
	}

	/** Clicks the side of the pixel at this spot of the block above the floor. */
	private static void onSide(GameTestHelper helper, ServerPlayer player, Direction side, int x, int y, int z) {
		Testing.rightClick(player, Testing.hit(
			helper, BLOCK, side, x + 0.5 + side.getStepX() * 0.5, y + 0.5 + side.getStepY() * 0.5, z + 0.5 + side.getStepZ() * 0.5
		));
	}

	private static void dig(GameTestHelper helper, ServerPlayer player, BlockPos block, int x, int y, int z) {
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(block), PixelGrid.index(x, y, z), 1));
	}

	private static void expectBlock(GameTestHelper helper, int x, int y, int z, Block block) {
		BlockState state = at(helper, BLOCK, x, y, z);
		helper.assertTrue(state.is(block), "no " + block.getDescriptionId() + " at " + x + " " + y + " " + z + ", but " + state);
	}

	private static void expectLanded(GameTestHelper helper, int x, int y, int z) {
		ServerLevel level = helper.getLevel();
		BlockPos hidden = Hidden.of(level.dimension(), helper.absolutePos(BLOCK), PixelGrid.index(x, y, z));
		helper.assertFalse(level.getServer().getLevel(Hidden.WORLD).getBlockState(hidden).is(Blocks.MOVING_PISTON), "still moving");
	}

	private static BlockState lever() {
		return Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.FACING, Direction.EAST);
	}

	// Pistons

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void pistonsPlacedByHandPushAndPull(GameTestHelper helper) {
		floor(helper);
		for (Block whole : new Block[] {Blocks.PISTON, Blocks.STICKY_PISTON, Blocks.TRIPWIRE, Blocks.COCOA, Blocks.SCAFFOLDING}) {
			helper.assertFalse(Pixels.isMaterial(whole.defaultBlockState()), "big ones should stay whole: " + whole);
		}
		ServerPlayer player = builder(helper, 5.5);
		// Looking west, so the pistons work back to the east.
		player.setYRot(90.0F);
		player.setYHeadRot(90.0F);
		Testing.hold(player, Items.PISTON, 1);
		onFloor(helper, player, 5, 8);
		Testing.hold(player, Items.STICKY_PISTON, 1);
		onFloor(helper, player, 5, 10);
		expectBlock(helper, 5, 0, 8, Blocks.PISTON);
		expectBlock(helper, 5, 0, 10, Blocks.STICKY_PISTON);
		helper.assertValueEqual(at(helper, BLOCK, 5, 0, 8).getValue(PistonBaseBlock.FACING), Direction.EAST, "facing");
		build(helper,
			new BlockPos(6, 0, 8), Blocks.OAK_PLANKS.defaultBlockState(), new BlockPos(6, 0, 10), Blocks.OAK_PLANKS.defaultBlockState(),
			new BlockPos(4, 0, 8), lever(), new BlockPos(4, 0, 10), lever());
		Runnable pull = () -> {
			for (int z : new int[] {8, 10}) {
				ServerPlayer puller = builder(helper, 4.5);
				Testing.rightClick(puller, Testing.hit(helper, BLOCK, Direction.UP, 4.5, 0.2, z + 0.5));
			}
		};
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(pull)
			.thenWaitUntil(() -> {
				expectBlock(helper, 7, 0, 8, Blocks.OAK_PLANKS);
				expectBlock(helper, 7, 0, 10, Blocks.OAK_PLANKS);
				expectBlock(helper, 6, 0, 10, Blocks.PISTON_HEAD);
			})
			.thenWaitUntil(() -> {
				expectLanded(helper, 7, 0, 8);
				expectLanded(helper, 7, 0, 10);
				expectLanded(helper, 6, 0, 10);
			})
			.thenIdle(10)
			.thenExecute(pull)
			.thenWaitUntil(() -> {
				helper.assertTrue(at(helper, BLOCK, 6, 0, 8).isAir(), "head still out");
				expectBlock(helper, 7, 0, 8, Blocks.OAK_PLANKS);
				expectBlock(helper, 6, 0, 10, Blocks.OAK_PLANKS);
				helper.assertTrue(at(helper, BLOCK, 7, 0, 10).isAir(), "sticky piston left it there");
			})
			.thenSucceed();
	}

	/** Taking away a piston that is out gives that one piston, and not another one from its head. */
	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void anOpenPistonComesBackOnce(GameTestHelper helper) {
		floor(helper);
		BlockState west = Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.WEST);
		// Redstone blocks hold them out, and the lever keeps the block looked after.
		build(helper,
			new BlockPos(8, 0, 8), west, new BlockPos(9, 0, 8), Blocks.REDSTONE_BLOCK.defaultBlockState(),
			new BlockPos(8, 0, 11), west, new BlockPos(9, 0, 11), Blocks.REDSTONE_BLOCK.defaultBlockState(),
			new BlockPos(2, 0, 2), lever());
		ServerPlayer player = builder(helper, 8.5);
		helper.startSequence()
			.thenWaitUntil(() -> {
				expectBlock(helper, 7, 0, 8, Blocks.PISTON_HEAD);
				expectBlock(helper, 7, 0, 11, Blocks.PISTON_HEAD);
			})
			.thenIdle(5)
			// One by the piston itself, the other by its head.
			.thenExecute(() -> dig(helper, player, BLOCK, 8, 0, 8))
			.thenIdle(10)
			.thenExecute(() -> {
				helper.assertTrue(at(helper, BLOCK, 7, 0, 8).isAir(), "head still there");
				helper.assertValueEqual(Testing.tinyCount(player, Items.PISTON), 1, "tiny pistons from the base");
				dig(helper, player, BLOCK, 7, 0, 11);
			})
			.thenIdle(10)
			.thenExecute(() -> {
				helper.assertTrue(at(helper, BLOCK, 8, 0, 11).isAir(), "piston still there");
				helper.assertValueEqual(Testing.tinyCount(player, Items.PISTON), 2, "tiny pistons after the head too");
			})
			.thenSucceed();
	}

	// Cocoa

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void cocoaPlacedByHandGrowsOnAJungleLog(GameTestHelper helper) {
		floor(helper);
		build(helper, new BlockPos(8, 0, 8), Blocks.JUNGLE_LOG.defaultBlockState(), new BlockPos(8, 1, 8), Blocks.JUNGLE_LOG.defaultBlockState());
		ServerPlayer player = builder(helper, 5.5);
		Testing.hold(player, Items.COCOA_BEANS, 1);
		onSide(helper, player, Direction.WEST, 8, 1, 8);
		expectBlock(helper, 7, 1, 8, Blocks.COCOA);
		helper.assertValueEqual(at(helper, BLOCK, 7, 1, 8).getValue(CocoaBlock.FACING), Direction.EAST, "facing the log");
		Runnable feed = () -> Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.WEST, 7.9, 1.6, 8.5));
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> {
				Testing.hold(player, Items.BONE_MEAL, 5);
				feed.run();
			})
			.thenIdle(3)
			.thenExecute(feed)
			.thenWaitUntil(() -> helper.assertValueEqual(at(helper, BLOCK, 7, 1, 8).getValue(CocoaBlock.AGE), 2, "age"))
			.thenExecute(() -> dig(helper, player, BLOCK, 7, 1, 8))
			.thenWaitUntil(() -> helper.assertValueEqual(Testing.tinyCount(player, Items.COCOA_BEANS), 3, "beans"))
			.thenSucceed();
	}

	// Tripwire

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleStringTripsLittleHooks(GameTestHelper helper) {
		floor(helper);
		build(helper, new BlockPos(4, 0, 8), Blocks.REDSTONE_LAMP.defaultBlockState(), new BlockPos(9, 0, 8), Blocks.REDSTONE_LAMP.defaultBlockState());
		ServerPlayer player = builder(helper, 7.0);
		Testing.hold(player, Items.TRIPWIRE_HOOK, 2);
		onSide(helper, player, Direction.EAST, 4, 0, 8);
		Testing.hold(player, Items.STRING, 2);
		onFloor(helper, player, 6, 8);
		onFloor(helper, player, 7, 8);
		expectBlock(helper, 6, 0, 8, Blocks.TRIPWIRE);
		expectBlock(helper, 7, 0, 8, Blocks.TRIPWIRE);
		Vec3 string = helper.absoluteVec(Testing.pixel(BLOCK, 6.5, 0.1, 8.5));
		ItemEntity item = new ItemEntity(helper.getLevel(), string.x, string.y, string.z, TinyItem.shrink(new ItemStack(Items.STICK)), 0, 0, 0);
		item.setNoGravity(true);
		item.setNeverPickUp();
		helper.startSequence()
			.thenIdle(5)
			// The second hook goes up last, and has to find the first one on its own.
			.thenExecute(() -> {
				Testing.hold(player, Items.TRIPWIRE_HOOK, 1);
				onSide(helper, player, Direction.WEST, 9, 0, 8);
				expectBlock(helper, 8, 0, 8, Blocks.TRIPWIRE_HOOK);
			})
			.thenWaitUntil(() -> {
				helper.assertTrue(at(helper, BLOCK, 5, 0, 8).getValue(TripWireHookBlock.ATTACHED), "first hook not attached");
				helper.assertTrue(at(helper, BLOCK, 6, 0, 8).getValue(TripWireBlock.ATTACHED), "string not attached");
			})
			.thenExecute(() -> {
				helper.assertFalse(at(helper, BLOCK, 4, 0, 8).getValue(RedstoneLampBlock.LIT), "lit with nobody there");
				helper.getLevel().addFreshEntity(item);
			})
			.thenWaitUntil(() -> {
				helper.assertTrue(at(helper, BLOCK, 4, 0, 8).getValue(RedstoneLampBlock.LIT), "first lamp dark");
				helper.assertTrue(at(helper, BLOCK, 9, 0, 8).getValue(RedstoneLampBlock.LIT), "second lamp dark");
			})
			.thenExecute(item::discard)
			.thenWaitUntil(() -> helper.assertFalse(at(helper, BLOCK, 4, 0, 8).getValue(RedstoneLampBlock.LIT), "still lit"))
			.thenSucceed();
	}

	// Scaffolding

	/** A little tower of three with one sticking out at the top. */
	private static ServerPlayer tower(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = builder(helper, 5.5);
		// Looking east, which is where clicking the top builds out to.
		player.setYRot(-90.0F);
		player.setYHeadRot(-90.0F);
		Testing.hold(player, Items.SCAFFOLDING, 4);
		onFloor(helper, player, 8, 8);
		onSide(helper, player, Direction.WEST, 8, 0, 8);
		onSide(helper, player, Direction.WEST, 8, 1, 8);
		onSide(helper, player, Direction.UP, 8, 2, 8);
		return player;
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleScaffoldingCanBeClimbed(GameTestHelper helper) {
		ServerPlayer player = tower(helper);
		for (int y = 0; y < 3; y++) {
			expectBlock(helper, 8, y, 8, Blocks.SCAFFOLDING);
			helper.assertValueEqual(at(helper, BLOCK, 8, y, 8).getValue(ScaffoldingBlock.DISTANCE), 0, "distance in the tower");
		}
		helper.assertValueEqual(at(helper, BLOCK, 9, 2, 8).getValue(ScaffoldingBlock.DISTANCE), 1, "distance sticking out");
		helper.assertTrue(at(helper, BLOCK, 9, 2, 8).getValue(ScaffoldingBlock.BOTTOM), "no floor under what sticks out");

		// Into it from the side, and up through it.
		Testing.move(helper, player, Testing.pixel(BLOCK, 7.5, 0, 8.5));
		player.move(MoverType.SELF, new Vec3(1.0 / 16, 0.0, 0.0));
		helper.assertTrue(Math.abs(player.getX() - helper.absoluteVec(Testing.pixel(BLOCK, 8.5, 0, 8.5)).x) < 1.0E-4, "bumped into the side");
		helper.assertTrue(player.onClimbable(), "nothing to climb");
		helper.assertTrue(player.getInBlockState().isScaffolding(player), "sneaking would hold on instead of going down");
		player.move(MoverType.SELF, new Vec3(0.0, 1.5 / 16, 0.0));
		helper.assertTrue(player.getY() - helper.absolutePos(BLOCK).getY() > 1.4 / 16, "bumped its head");

		// On top, and sneaking back down.
		Testing.move(helper, player, Testing.pixel(BLOCK, 8.5, 3.5, 8.5));
		player.move(MoverType.SELF, new Vec3(0.0, -2.0 / 16, 0.0));
		double top = (player.getY() - helper.absolutePos(BLOCK).getY()) * 16;
		helper.assertTrue(Math.abs(top - 3.0) < 1.0E-3, "should stand on top, but is at " + top);
		player.setShiftKeyDown(true);
		player.move(MoverType.SELF, new Vec3(0.0, -2.0 / 16, 0.0));
		double down = (player.getY() - helper.absolutePos(BLOCK).getY()) * 16;
		helper.assertTrue(Math.abs(down - 1.0) < 1.0E-3, "should sink while sneaking, but is at " + down);
		helper.succeed();
	}

	// Away from the others, or a giant landing in the test next door takes it down first.
	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = "quiet")
	public static void littleScaffoldingComesDownWithoutItsFoot(GameTestHelper helper) {
		ServerPlayer player = tower(helper);
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				expectBlock(helper, 9, 2, 8, Blocks.SCAFFOLDING);
				dig(helper, player, BLOCK, 8, 0, 8);
			})
			.thenWaitUntil(() -> {
				helper.assertTrue(Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).count() == 0, "some stayed up");
				helper.assertValueEqual(Testing.tinyCount(player, Items.SCAFFOLDING), 4, "scaffolding back");
			})
			.thenSucceed();
	}

	// Sea pickles and coral

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void coralAndSeaPicklesGoDownDry(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = builder(helper, 5.5);
		Item[] items = {Items.SEA_PICKLE, Items.TUBE_CORAL, Items.BRAIN_CORAL_FAN, Items.DEAD_HORN_CORAL_FAN};
		Block[] blocks = {Blocks.SEA_PICKLE, Blocks.TUBE_CORAL, Blocks.BRAIN_CORAL_FAN, Blocks.DEAD_HORN_CORAL_FAN};
		for (int i = 0; i < items.length; i++) {
			Testing.hold(player, items[i], 1);
			onFloor(helper, player, 3 + i * 2, 8);
			expectBlock(helper, 3 + i * 2, 0, 8, blocks[i]);
			helper.assertFalse(at(helper, BLOCK, 3 + i * 2, 0, 8).getValue(BlockStateProperties.WATERLOGGED), "wet " + blocks[i]);
		}
		build(helper, new BlockPos(12, 1, 8), Blocks.STONE.defaultBlockState());
		Testing.hold(player, Items.BRAIN_CORAL_FAN, 1);
		onSide(helper, player, Direction.WEST, 12, 1, 8);
		expectBlock(helper, 11, 1, 8, Blocks.BRAIN_CORAL_WALL_FAN);
		helper.assertValueEqual(at(helper, BLOCK, 11, 1, 8).getValue(BaseCoralWallFanBlock.FACING), Direction.WEST, "facing off the wall");
		helper.assertTrue(player.getMainHandItem().isEmpty(), "fan not used up");
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void aSeaPickleInADropIsWet(GameTestHelper helper) {
		floor(helper);
		// A hole in the floor with a drop of water in it.
		build(helper, new BlockPos(6, -1, 8), Blocks.WATER.defaultBlockState());
		ServerPlayer player = builder(helper, 6.5);
		Testing.hold(player, Items.SEA_PICKLE, 1);
		Testing.rightClick(player, Testing.hit(helper, FLOOR, Direction.UP, 6.5, 15, 8.5));
		BlockState pickle = at(helper, FLOOR, 6, 15, 8);
		helper.assertTrue(pickle.is(Blocks.SEA_PICKLE) && pickle.getValue(BlockStateProperties.WATERLOGGED), "no wet pickle, but " + pickle);
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> dig(helper, player, FLOOR, 6, 15, 8))
			.thenWaitUntil(() -> {
				helper.assertTrue(at(helper, FLOOR, 6, 15, 8).is(Blocks.WATER), "water gone with it");
				helper.assertValueEqual(Testing.tinyCount(player, Items.SEA_PICKLE), 1, "pickle back");
			})
			.thenSucceed();
	}

	// What a normal item is worth

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void normalFoodIsOneTinyPlant(GameTestHelper helper) {
		floor(helper);
		build(helper,
			new BlockPos(4, -1, 8), Blocks.FARMLAND.defaultBlockState(), new BlockPos(6, -1, 8), Blocks.FARMLAND.defaultBlockState(),
			new BlockPos(8, -1, 8), Blocks.FARMLAND.defaultBlockState(), new BlockPos(10, -1, 8), Pixel.natural(Blocks.MYCELIUM.defaultBlockState()));
		ServerPlayer player = builder(helper, 7.0);
		// Placing a mushroom takes sneaking.
		player.setShiftKeyDown(true);
		Item[] items = {Items.CARROT, Items.POTATO, Items.SWEET_BERRIES, Items.RED_MUSHROOM};
		for (int i = 0; i < items.length; i++) {
			player.getInventory().clearContent();
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(items[i], 3));
			Testing.rightClick(player, Testing.hit(helper, FLOOR, Direction.UP, 4.5 + i * 2, 16, 8.5));
			helper.assertFalse(at(helper, BLOCK, 4 + i * 2, 0, 8).isAir(), "not planted: " + items[i]);
			helper.assertValueEqual(player.getInventory().countItem(items[i]), 2, "normal ones left of " + items[i]);
			helper.assertValueEqual(Testing.tinyCount(player, items[i]), 0, "tiny ones from " + items[i]);
		}
		PixelActions.undo(player);
		helper.assertValueEqual(player.getInventory().countItem(Items.RED_MUSHROOM), 3, "undo gives the normal one back");
		helper.assertValueEqual(Testing.tinyCount(player, Items.RED_MUSHROOM), 0, "and no tiny one");
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void powderSnowLeavesItsBucket(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = builder(helper, 5.5);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.POWDER_SNOW_BUCKET));
		onFloor(helper, player, 5, 8);
		expectBlock(helper, 5, 0, 8, Blocks.POWDER_SNOW);
		helper.assertTrue(player.getMainHandItem().is(Items.BUCKET), "holding " + player.getMainHandItem());
		helper.assertValueEqual(Testing.tinyCount(player, Items.POWDER_SNOW_BUCKET), 0, "tiny full buckets");
		helper.assertValueEqual(Testing.tinyCount(player, Items.BUCKET), 0, "tiny empty buckets");

		PixelActions.undo(player);
		helper.assertValueEqual(player.getInventory().countItem(Items.POWDER_SNOW_BUCKET), 1, "full bucket back");
		helper.assertValueEqual(player.getInventory().countItem(Items.BUCKET), 0, "empty bucket taken back");

		// A tiny one leaves a tiny bucket, and the snow breaks into nothing.
		player.getInventory().clearContent();
		Testing.hold(player, Items.POWDER_SNOW_BUCKET, 1);
		onFloor(helper, player, 7, 8);
		helper.assertValueEqual(Testing.tinyCount(player, Items.BUCKET), 1, "tiny bucket");
		dig(helper, player, BLOCK, 7, 0, 8);
		helper.assertTrue(at(helper, BLOCK, 7, 0, 8).isAir(), "snow still there");
		helper.assertValueEqual(Testing.tinyCount(player, Items.POWDER_SNOW_BUCKET), 0, "buckets of snow from digging");
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void aCakeIsOneCakeAndABlockIsMany(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = builder(helper, 7.0);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.CAKE));
		onFloor(helper, player, 5, 8);
		expectBlock(helper, 5, 0, 8, Blocks.CAKE);
		helper.assertTrue(player.getMainHandItem().isEmpty(), "cake not used up");
		helper.assertValueEqual(Testing.tinyCount(player, Items.CAKE), 0, "tiny cakes");

		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.PISTON));
		onFloor(helper, player, 9, 8);
		helper.assertValueEqual(Testing.tinyCount(player, Items.PISTON), 63, "tiny pistons");
		helper.succeed();
	}
}
