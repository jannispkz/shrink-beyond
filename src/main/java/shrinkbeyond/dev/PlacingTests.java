package shrinkbeyond.dev;

import net.minecraft.world.item.DyeColor;
import java.util.stream.IntStream;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BaseCoralWallFanBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.ScaffoldingBlock;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.circuit.Hidden;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.Brush;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;

/** What tiny players put down by hand, and what it costs them. */
@GameTestNamespace(ShrinkBeyond.ID)
public class PlacingTests {
	private static final String EMPTY = Testing.EMPTY;
	/** The air above the floor. Pixels of the floor are at height -1 from here. */
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	private static final BlockPos FLOOR = BLOCK.below();
	private static final int TIMEOUT = 1200;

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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT, environment = "quiet")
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

	// Snow

	/** Normal players walk through a thin layer of it, but to someone tiny it is ground to look at, dig and build on. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void tinyPlayersDigAndBuildOnThinSnow(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.SNOW);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8.5, 2, 8.5), Items.AIR);
		player.setXRot(90.0F);
		HitResult down = player.pick(player.blockInteractionRange(), 1.0F, false);
		helper.assertTrue(down instanceof BlockHitResult hit && hit.getBlockPos().equals(helper.absolutePos(BLOCK)), "looks through the snow: " + down);
		Testing.hold(player, Items.OAK_PLANKS, 1);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 5.5, 2, 5.5));
		expectBlock(helper, 5, 2, 5, Blocks.OAK_PLANKS);
		expectBlock(helper, 5, 1, 5, Blocks.SNOW);
		player.setItemInHand(InteractionHand.MAIN_HAND, TinyItem.shrink(new ItemStack(Items.IRON_SHOVEL)));
		dig(helper, player, BLOCK, 11, 1, 11);
		expectBlock(helper, 11, 1, 11, Blocks.AIR);
		expectBlock(helper, 11, 0, 11, Blocks.SNOW);
		helper.succeed();
	}

	// Vines, lichen and dripleaf

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void vinesAndLichenCoverTwoSidesOfACorner(GameTestHelper helper) {
		floor(helper);
		Item[] items = {Items.GLOW_LICHEN, Items.VINE};
		for (int i = 0; i < items.length; i++) {
			int x = 5 + i * 6;
			ServerPlayer player = builder(helper, x - 0.5);
			build(helper, new BlockPos(x, 1, 9), Blocks.STONE.defaultBlockState(), new BlockPos(x + 1, 1, 8), Blocks.STONE.defaultBlockState());
			Testing.hold(player, items[i], 3);
			onSide(helper, player, Direction.NORTH, x, 1, 9);
			onSide(helper, player, Direction.WEST, x + 1, 1, 8);
			BlockState both = at(helper, BLOCK, x, 1, 8);
			helper.assertTrue(both.getValue(BlockStateProperties.SOUTH) && both.getValue(BlockStateProperties.EAST), "not on both sides: " + both);
			helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "left over of " + items[i]);
			// There is no side left, so a third one goes nowhere.
			onSide(helper, player, Direction.NORTH, x, 1, 9);
			helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "left over of " + items[i] + " after a third");
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void dripleafGoesOnTheWayItsStemGoes(GameTestHelper helper) {
		floor(helper);
		build(helper, new BlockPos(8, 0, 8), Blocks.DIRT.defaultBlockState(),
			new BlockPos(8, 1, 8), Blocks.BIG_DRIPLEAF.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
		ServerPlayer player = builder(helper, 8.5);
		Testing.hold(player, Items.BIG_DRIPLEAF, 1);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 8.5, 2, 8.5));
		expectBlock(helper, 8, 2, 8, Blocks.BIG_DRIPLEAF);
		expectBlock(helper, 8, 1, 8, Blocks.BIG_DRIPLEAF_STEM);
		helper.assertValueEqual(at(helper, BLOCK, 8, 2, 8).getValue(BlockStateProperties.HORIZONTAL_FACING), Direction.EAST, "the way the new leaf goes");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void vinesHangDownFromVinesAbove(GameTestHelper helper) {
		floor(helper);
		BlockState vine = Blocks.VINE.defaultBlockState().setValue(BlockStateProperties.SOUTH, true);
		BlockState stone = Blocks.STONE.defaultBlockState();
		// There is a wall to the south of both, and one to the east of the upper one alone.
		build(helper, new BlockPos(8, 1, 9), stone, new BlockPos(8, 2, 9), stone, new BlockPos(9, 2, 8), stone);
		build(helper, new BlockPos(8, 2, 8), vine.setValue(BlockStateProperties.EAST, true), new BlockPos(8, 1, 8), vine);
		ServerPlayer player = builder(helper, 7.5);
		Testing.hold(player, Items.VINE, 2);
		onSide(helper, player, Direction.NORTH, 8, 1, 9);
		helper.assertTrue(at(helper, BLOCK, 8, 1, 8).getValue(BlockStateProperties.EAST), "not under the other: " + at(helper, BLOCK, 8, 1, 8));
		helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "vines left");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void vinesGoStraightDownUnderAnOverhang(GameTestHelper helper) {
		floor(helper);
		// The wall ends where the upper vine does.
		build(helper, new BlockPos(8, 4, 9), Blocks.STONE.defaultBlockState(),
			new BlockPos(8, 4, 8), Blocks.VINE.defaultBlockState().setValue(BlockStateProperties.SOUTH, true));
		ServerPlayer player = builder(helper, 7.5);
		Testing.hold(player, Items.VINE, 3);
		onSide(helper, player, Direction.DOWN, 8, 4, 8);
		onSide(helper, player, Direction.DOWN, 8, 3, 8);
		for (int y = 2; y <= 3; y++) {
			expectBlock(helper, 8, y, 8, Blocks.VINE);
			helper.assertTrue(at(helper, BLOCK, 8, y, 8).getValue(BlockStateProperties.SOUTH), "not the side it hangs from: " + at(helper, BLOCK, 8, y, 8));
		}
		helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "vines left");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void everySideOfASculkVeinComesBack(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = builder(helper, 7.5);
		BlockState stone = Blocks.STONE.defaultBlockState();
		build(helper, new BlockPos(8, 0, 8), stone, new BlockPos(8, 1, 9), stone, new BlockPos(9, 1, 8), stone);
		Testing.hold(player, Items.SCULK_VEIN, 3);
		onSide(helper, player, Direction.NORTH, 8, 1, 9);
		onSide(helper, player, Direction.WEST, 9, 1, 8);
		onSide(helper, player, Direction.UP, 8, 0, 8);
		expectBlock(helper, 8, 1, 8, Blocks.SCULK_VEIN);
		helper.assertTrue(player.getMainHandItem().isEmpty(), "not all used: " + player.getMainHandItem());
		dig(helper, player, BLOCK, 8, 1, 8);
		expectBlock(helper, 8, 1, 8, Blocks.AIR);
		helper.assertValueEqual(Testing.tinyCount(player, Items.SCULK_VEIN), 3, "veins back");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void dripleafStemsComeBackAndDoNotStandAlone(GameTestHelper helper) {
		floor(helper);
		for (int x : new int[] {5, 11}) {
			build(helper, new BlockPos(x, 0, 8), Blocks.DIRT.defaultBlockState(),
				new BlockPos(x, 1, 8), Blocks.BIG_DRIPLEAF_STEM.defaultBlockState(), new BlockPos(x, 2, 8), Blocks.BIG_DRIPLEAF.defaultBlockState());
		}
		ServerPlayer player = builder(helper, 8.5);
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				dig(helper, player, BLOCK, 5, 2, 8);
				dig(helper, player, BLOCK, 11, 1, 8);
			})
			.thenWaitUntil(() -> {
				for (int x : new int[] {5, 11}) {
					expectBlock(helper, x, 1, 8, Blocks.AIR);
					expectBlock(helper, x, 2, 8, Blocks.AIR);
				}
			})
			.thenWaitUntil(() -> helper.assertValueEqual(Testing.tinyCount(player, Items.BIG_DRIPLEAF), 4, "dripleaves back"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleChorusGivesNoStems(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = builder(helper, 8.5);
		for (int x = 6; x < 11; x += 2) {
			build(helper, new BlockPos(x, 0, 8), Blocks.END_STONE.defaultBlockState(),
				new BlockPos(x, 1, 8), Blocks.CHORUS_PLANT.defaultBlockState().setValue(BlockStateProperties.DOWN, true));
			dig(helper, player, BLOCK, x, 1, 8);
			expectBlock(helper, x, 1, 8, Blocks.AIR);
		}
		helper.assertValueEqual(Testing.tinyCount(player, Items.CHORUS_PLANT), 0, "stems");
		helper.assertTrue(Testing.tinyCount(player, Items.CHORUS_FRUIT) <= 3, "more than one fruit a stem");
		helper.succeed();
	}

	/** Someone with no room left gets it on the floor, where a pile of more than a slot holds could not be saved. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void undoingSomethingBigDropsOrdinaryPiles(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = builder(helper, 8.5);
		for (int slot = 0; slot < player.getInventory().getNonEquipmentItems().size(); slot++) {
			player.getInventory().getNonEquipmentItems().set(slot, new ItemStack(Items.COBBLESTONE, 64));
		}
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_PLANKS, 64));
		Brush.set(player, 8);
		onFloor(helper, player, 10, 10);
		Brush.set(player, 1);
		expectBlock(helper, 10, 4, 10, Blocks.OAK_PLANKS);
		PixelActions.undo(player);
		expectBlock(helper, 10, 4, 10, Blocks.AIR);
		int lying = 0;
		for (ItemEntity item : helper.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(2.0))) {
			helper.assertTrue(item.getItem().getCount() <= 64, "a pile of " + item.getItem().getCount());
			lying += TinyItem.grow(item.getItem()).is(Items.OAK_PLANKS) ? item.getItem().getCount() : 0;
		}
		helper.assertValueEqual(lying, 512, "planks back");
		helper.succeed();
	}

	// Sea pickles and coral

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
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

	// Holding on

	/** What falls off because its hold is gone needs no tool of its own, as at normal size. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void whatFallsOffIsNotLostWithTheWrongTool(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(FLOOR, Blocks.OAK_PLANKS);
		BlockState door = Blocks.IRON_DOOR.defaultBlockState();
		build(helper,
			new BlockPos(4, 0, 8), Blocks.LANTERN.defaultBlockState(),
			new BlockPos(8, 0, 8), door, new BlockPos(8, 1, 8), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 6.5, 0, 5.5), Items.IRON_AXE);
		player.getAttribute(Attributes.BLOCK_BREAK_SPEED).setBaseValue(1000.0);
		dig(helper, player, FLOOR, 4, 15, 8);
		dig(helper, player, FLOOR, 8, 15, 8);
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				helper.assertTrue(at(helper, BLOCK, 4, 0, 8).isAir() && at(helper, BLOCK, 8, 1, 8).isAir(), "still hanging there");
				helper.assertValueEqual(Testing.tinyCount(player, Items.LANTERN), 1, "tiny lanterns");
				helper.assertValueEqual(Testing.tinyCount(player, Items.IRON_DOOR), 1, "tiny iron doors");
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleIronDoorComesBackWhole(GameTestHelper helper) {
		floor(helper);
		BlockState door = Blocks.IRON_DOOR.defaultBlockState();
		for (int x : new int[] {4, 6, 8, 10}) {
			build(helper, new BlockPos(x, 0, 8), door, new BlockPos(x, 1, 8), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
		}
		ServerPlayer bare = builder(helper, 6.5);
		bare.getAttribute(Attributes.BLOCK_BREAK_SPEED).setBaseValue(1000.0);
		ServerPlayer tooled = Testing.tiny(helper, Testing.pixel(BLOCK, 9.5, 0, 5.5), Items.IRON_PICKAXE);
		tooled.getAttribute(Attributes.BLOCK_BREAK_SPEED).setBaseValue(1000.0);
		dig(helper, bare, BLOCK, 4, 0, 8);
		dig(helper, bare, BLOCK, 6, 1, 8);
		for (int x : new int[] {4, 6}) {
			helper.assertTrue(at(helper, BLOCK, x, 0, 8).isAir() && at(helper, BLOCK, x, 1, 8).isAir(), "half a door left at " + x);
		}
		helper.assertValueEqual(Testing.tinyCount(bare, Items.IRON_DOOR), 2, "doors by hand");
		dig(helper, tooled, BLOCK, 8, 0, 8);
		dig(helper, tooled, BLOCK, 10, 1, 8);
		helper.assertValueEqual(Testing.tinyCount(tooled, Items.IRON_DOOR), 2, "doors with a pickaxe");
		helper.succeed();
	}

	/** The same for someone of normal size who takes the whole block it is on. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleThingsInABlockAreNotLostWithTheWrongTool(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.OAK_SLAB);
		build(helper, new BlockPos(8, 8, 8), Blocks.LANTERN.defaultBlockState());
		ServerPlayer tiny = builder(helper, 8.5);
		ServerPlayer big = Testing.survivor(helper, Testing.pixel(BLOCK, 8, 0, -16), Items.IRON_AXE);
		big.gameMode.destroyBlock(helper.absolutePos(BLOCK));
		helper.assertBlockPresent(Blocks.AIR, BLOCK);
		helper.assertValueEqual(Testing.tinyCount(tiny, Items.LANTERN), 1, "tiny lanterns");
		helper.succeed();
	}

	/** The block a tool breaks on is still dug with it. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void theLastUseOfAPickaxeLosesNothing(GameTestHelper helper) {
		floor(helper);
		build(helper, new BlockPos(4, 0, 8), Blocks.STONE_BRICKS.defaultBlockState(), new BlockPos(8, 0, 8), Blocks.STONE_BRICKS.defaultBlockState());
		ServerPlayer tiny = builder(helper, 6.5);
		ServerPlayer big = Testing.survivor(helper, Testing.pixel(BLOCK, 8, 0, -16), Items.IRON_PICKAXE);
		big.getMainHandItem().setDamageValue(big.getMainHandItem().getMaxDamage() - 1);
		big.gameMode.destroyBlock(helper.absolutePos(BLOCK));
		helper.assertBlockPresent(Blocks.AIR, BLOCK);
		helper.assertTrue(big.getMainHandItem().isEmpty(), "the pickaxe did not break");
		helper.assertValueEqual(Testing.tinyCount(tiny, Items.STONE_BRICKS), 2, "tiny stone bricks");

		// And a big block that somebody tiny dug into.
		helper.setBlock(BLOCK, Blocks.COBBLESTONE);
		tiny.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
		dig(helper, tiny, BLOCK, 6, 0, 0);
		helper.assertTrue(at(helper, BLOCK, 6, 0, 0).isAir(), "no hole");
		big.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
		big.getMainHandItem().setDamageValue(big.getMainHandItem().getMaxDamage() - 1);
		big.gameMode.destroyBlock(helper.absolutePos(BLOCK));
		helper.assertTrue(big.getMainHandItem().isEmpty(), "the second pickaxe did not break");
		helper.assertTrue(helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(1.0)).stream()
			.anyMatch(item -> item.getItem().is(Items.COBBLESTONE) || !TinyItem.isTiny(item.getItem())), "the dug block is lost");
		helper.succeed();
	}

	/** A tiny pickaxe is no better than a hand for somebody big, not even the moment it breaks. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void theLastUseOfATinyPickaxeGivesSomebodyBigNothingMore(GameTestHelper helper) {
		floor(helper);
		ServerPlayer big = Testing.survivor(helper, Testing.pixel(BLOCK, 8, 0, -16), Items.IRON_PICKAXE);
		for (boolean last : new boolean[] {false, true}) {
			build(helper, new BlockPos(4, 0, 8), Blocks.STONE_BRICKS.defaultBlockState());
			ItemStack pickaxe = TinyItem.shrink(new ItemStack(Items.IRON_PICKAXE));
			if (last) {
				pickaxe.setDamageValue(pickaxe.getMaxDamage() - 1);
			}
			big.setItemInHand(InteractionHand.MAIN_HAND, pickaxe);
			big.gameMode.destroyBlock(helper.absolutePos(BLOCK));
			helper.assertBlockPresent(Blocks.AIR, BLOCK);
			helper.assertTrue(big.getMainHandItem().isEmpty() == last, "in the hand: " + big.getMainHandItem());
			var lying = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(1.0));
			helper.assertTrue(lying.isEmpty(), (last ? "the last use" : "any other use") + " left " + lying.stream().map(ItemEntity::getItem).toList());
		}
		helper.succeed();
	}

	/** The side of a slab holds nothing, so what is put there goes onto the floor beside it, as at normal size. */
	@GameTest(structure = EMPTY)
	public static void thingsGoOntoTheFloorBesideASlab(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8.5, 0, 12.5), Items.AIR);
		Item[] things = {Items.TORCH, Items.REDSTONE_TORCH, Items.LEVER, Items.STONE_BUTTON};
		for (int i = 0; i < things.length; i++) {
			int x = 3 + i * 2;
			build(helper, new BlockPos(x, 0, 8), Blocks.STONE_SLAB.defaultBlockState());
			Testing.hold(player, things[i], 1);
			Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.SOUTH, x + 0.5, 0.25, 9));
			player.closeContainer();
			BlockState put = at(helper, BLOCK, x, 0, 9);
			helper.assertTrue(put.getBlock().asItem() == things[i], "no " + things[i] + " beside the slab, but " + put);
			boolean flat = put.getOptionalValue(BlockStateProperties.ATTACH_FACE).map(face -> face == AttachFace.FLOOR).orElse(put.is(((BlockItem) things[i]).getBlock()));
			helper.assertTrue(flat, "not on the floor, but " + put);
		}
		// A ladder has no use for the floor, and takes the wall on the other side.
		build(helper, new BlockPos(8, 0, 4), Blocks.STONE_SLAB.defaultBlockState(), new BlockPos(8, 0, 6), Blocks.STONE.defaultBlockState());
		Testing.hold(player, Items.LADDER, 1);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.SOUTH, 8.5, 0.25, 5));
		helper.assertTrue(at(helper, BLOCK, 8, 0, 5).is(Blocks.LADDER) && at(helper, BLOCK, 8, 0, 5).getValue(BlockStateProperties.HORIZONTAL_FACING) == Direction.NORTH, "no ladder, but " + at(helper, BLOCK, 8, 0, 5));
		// But none goes in front of another one, also with a wall beside it.
		build(helper, new BlockPos(12, 0, 8), Blocks.STONE.defaultBlockState(), new BlockPos(13, 0, 10), Blocks.STONE.defaultBlockState());
		Testing.hold(player, Items.LADDER, 2);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.SOUTH, 12.5, 0.5, 9));
		expectBlock(helper, 12, 0, 9, Blocks.LADDER);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.SOUTH, 12.5, 0.5, 9.2));
		expectBlock(helper, 12, 0, 10, Blocks.AIR);
		// A hanging sign finds the ceiling, and not the wall beside it.
		build(helper, new BlockPos(3, 1, 12), Blocks.STONE_SLAB.defaultBlockState(), new BlockPos(3, 2, 13), Blocks.STONE.defaultBlockState(), new BlockPos(4, 1, 13), Blocks.STONE.defaultBlockState());
		Testing.hold(player, Items.OAK_HANGING_SIGN, 1);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.SOUTH, 3.5, 1.25, 13));
		expectBlock(helper, 3, 1, 13, Blocks.OAK_HANGING_SIGN);
		helper.succeed();
	}

	/** As at normal size, where water is no more in the way of the one half than of the other. */
	@GameTest(structure = EMPTY)
	public static void bothHalvesOfABedGoIntoWater(GameTestHelper helper) {
		floor(helper);
		BlockState stone = Blocks.STONE.defaultBlockState();
		build(helper, new BlockPos(6, 0, 7), stone, new BlockPos(8, 0, 7), stone, new BlockPos(7, 0, 8), stone, new BlockPos(7, 0, 7), Blocks.WATER.defaultBlockState());
		ServerPlayer player = builder(helper, 7.5);
		player.setYRot(0.0F);
		Testing.hold(player, Items.BED.pick(DyeColor.RED), 1);
		onFloor(helper, player, 7, 6);
		expectBlock(helper, 7, 0, 6, Blocks.BED.pick(DyeColor.RED));
		expectBlock(helper, 7, 0, 7, Blocks.BED.pick(DyeColor.RED));
		helper.succeed();
	}

	/** A lantern put against a wall goes by what there is to hold it, as a big one does. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLanternByAWallHangsUnderTheCeiling(GameTestHelper helper) {
		floor(helper);
		BlockState stone = Blocks.STONE.defaultBlockState();
		build(helper, new BlockPos(5, 4, 8), stone, new BlockPos(5, 5, 8), stone, new BlockPos(5, 5, 7), stone, new BlockPos(9, 0, 8), stone);
		ServerPlayer player = builder(helper, 7.0);
		Testing.hold(player, Items.LANTERN, 2);
		player.setXRot(10.0F);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 5.5, 4.5, 8));
		helper.assertTrue(at(helper, BLOCK, 5, 4, 7).is(Blocks.LANTERN), "no lantern under the ceiling, but " + at(helper, BLOCK, 5, 4, 7));
		helper.assertTrue(at(helper, BLOCK, 5, 4, 7).getValue(LanternBlock.HANGING), "stands on nothing");
		player.setXRot(-10.0F);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 9.5, 0.5, 8));
		helper.assertTrue(at(helper, BLOCK, 9, 0, 7).is(Blocks.LANTERN), "no lantern on the floor, but " + at(helper, BLOCK, 9, 0, 7));
		helper.assertFalse(at(helper, BLOCK, 9, 0, 7).getValue(LanternBlock.HANGING), "hangs from nothing");
		helper.succeed();
	}

	// Floating

	/** A pool with room for water three pixels deep, in the block above the floor. */
	private static void pool(GameTestHelper helper, int deep) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.STONE);
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		BlockPos origin = helper.absolutePos(BLOCK);
		for (int x = 6; x < 11; x++) {
			for (int z = 6; z < 11; z++) {
				for (int y = 15 - deep; y < 16; y++) {
					pixels.set(new BlockPos(origin.getX() * 16 + x, origin.getY() * 16 + y, origin.getZ() * 16 + z),
						Pixel.built(y == 15 ? Blocks.AIR.defaultBlockState() : Blocks.WATER.defaultBlockState()));
				}
			}
		}
		helper.assertTrue(pixels.write(), "no pool");
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aTinyLilyPadGoesOnALittlePool(GameTestHelper helper) {
		pool(helper, 2);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8.5, 16, 4.5), Items.AIR);
		Testing.hold(player, Items.LILY_PAD, 2);
		// The look goes through the water to the ground under it.
		Vec3 ground = helper.absoluteVec(Testing.pixel(BLOCK, 8.5, 13, 8.5));
		player.lookAt(EntityAnchorArgument.Anchor.EYES, ground);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 8.5, 13, 8.5));
		long pads = IntStream.range(0, PixelGrid.VOLUME).filter(i -> Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).get(i).is(Blocks.LILY_PAD)).count();
		helper.assertValueEqual(pads, 1L, "lily pads");
		helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "left in hand");
		for (int x = 6; x < 11; x++) {
			for (int z = 6; z < 11; z++) {
				helper.assertTrue(at(helper, BLOCK, x, 14, z).is(Blocks.WATER), "no water left at " + x + " " + z);
			}
		}
		helper.succeed();
	}

	/** Where the ground is out of reach there is nothing to click, as with a big lily pad on a lake. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aTinyLilyPadGoesOnDeepWater(GameTestHelper helper) {
		pool(helper, 14);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8.5, 16, 5.5), Items.AIR);
		Testing.hold(player, Items.LILY_PAD, 1);
		player.lookAt(EntityAnchorArgument.Anchor.EYES, helper.absoluteVec(Testing.pixel(BLOCK, 8.5, 12, 8.0)));
		player.gameMode.useItem(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
		long pads = IntStream.range(0, PixelGrid.VOLUME).filter(i -> Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).get(i).is(Blocks.LILY_PAD)).count();
		helper.assertValueEqual(pads, 1L, "lily pads");
		helper.assertTrue(player.getMainHandItem().isEmpty(), "still in hand");
		helper.succeed();
	}
}
