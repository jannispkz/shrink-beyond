package shrinkbeyond.dev;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.TinyItem;

/** Tiny redstone, run by the game's own rules in the hidden world. */
@GameTestHolder(ShrinkBeyond.ID)
public class CircuitTests {
	private static final String EMPTY = Testing.EMPTY;
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	private static final int TIMEOUT = 1200;

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			helper.setBlock(new BlockPos(x, 1, 2), Blocks.STONE);
		}
	}

	/** Puts little blocks in, along the middle of a block, and lets them take their shape as when placed. */
	private static void build(GameTestHelper helper, BlockPos block, Object... at) {
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		BlockPos origin = helper.absolutePos(block);
		BlockPos first = new BlockPos(origin.getX() * 16, origin.getY() * 16, origin.getZ() * 16);
		for (int i = 0; i < at.length; i += 2) {
			BlockPos pixel = at[i] instanceof Integer x ? new BlockPos(x, 0, 8) : (BlockPos) at[i];
			pixels.set(first.offset(pixel), Pixel.built((BlockState) at[i + 1]));
		}
		pixels.updateNeighbours();
		helper.assertTrue(pixels.write(), "could not build");
	}

	private static BlockState at(GameTestHelper helper, BlockPos block, int x, int y) {
		return Pixels.read(helper.getLevel(), helper.absolutePos(block)).get(x, y, 8);
	}

	private static BlockState dust() {
		BlockState state = Blocks.REDSTONE_WIRE.defaultBlockState();
		for (Direction side : Direction.Plane.HORIZONTAL) {
			state = state.setValue(RedStoneWireBlock.PROPERTY_BY_DIRECTION.get(side), RedstoneSide.SIDE);
		}
		return state;
	}

	private static BlockState lever() {
		return Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.FACING, Direction.EAST);
	}

	private static BlockState lamp() {
		return Blocks.REDSTONE_LAMP.defaultBlockState();
	}

	/** A tiny player pulls the little lever at this pixel. */
	private static void pull(GameTestHelper helper, BlockPos block, int x) {
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(block, x + 0.5, 0, 6.0), Items.AIR);
		Testing.rightClick(player, Testing.hit(helper, block, Direction.UP, x + 0.5, 0.2, 8.5));
	}

	private static void expectLamp(GameTestHelper helper, BlockPos block, int x, boolean lit) {
		BlockState state = at(helper, block, x, 0);
		helper.assertTrue(state.is(Blocks.REDSTONE_LAMP), "no lamp, but " + state);
		helper.assertValueEqual(state.getValue(RedstoneLampBlock.LIT), lit, "little lamp lit");
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleLeverLightsLittleLamp(GameTestHelper helper) {
		floor(helper);
		build(helper, BLOCK, 2, lever(), 3, dust(), 4, dust(), 5, dust(), 6, lamp());
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> {
				expectLamp(helper, BLOCK, 6, false);
				pull(helper, BLOCK, 2);
			})
			.thenWaitUntil(() -> expectLamp(helper, BLOCK, 6, true))
			.thenExecute(() -> {
				helper.assertValueEqual(at(helper, BLOCK, 3, 0).getValue(RedStoneWireBlock.POWER), 15, "power next to the lever");
				helper.assertValueEqual(at(helper, BLOCK, 5, 0).getValue(RedStoneWireBlock.POWER), 13, "power two pixels on");
				helper.assertTrue(at(helper, BLOCK, 2, 0).getValue(LeverBlock.POWERED), "lever not down");
				pull(helper, BLOCK, 2);
			})
			.thenWaitUntil(() -> expectLamp(helper, BLOCK, 6, false))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleWireCrossesIntoTheNextBlock(GameTestHelper helper) {
		floor(helper);
		BlockPos west = BLOCK.west();
		build(helper, west, 12, lever(), 13, dust(), 14, dust(), 15, dust());
		build(helper, BLOCK, 0, dust(), 1, dust(), 2, lamp());
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> pull(helper, west, 12))
			.thenWaitUntil(() -> expectLamp(helper, BLOCK, 2, true))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void bigLeverPowersLittleWire(GameTestHelper helper) {
		floor(helper);
		BlockPos west = BLOCK.west();
		helper.setBlock(west, lever());
		build(helper, BLOCK, 0, dust(), 1, dust(), 2, lamp());
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> {
				expectLamp(helper, BLOCK, 2, false);
				helper.pullLever(west);
			})
			.thenWaitUntil(() -> expectLamp(helper, BLOCK, 2, true))
			.thenExecute(() -> helper.pullLever(west))
			.thenWaitUntil(() -> expectLamp(helper, BLOCK, 2, false))
			.thenSucceed();
	}

	/** A little wire and a big one next to it must not keep each other on after the lever is off. */
	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleWirePowersBigWireAndLetsGo(GameTestHelper helper) {
		floor(helper);
		BlockPos east = BLOCK.east();
		helper.setBlock(east, dust());
		helper.setBlock(east.east(), Blocks.REDSTONE_LAMP);
		build(helper, BLOCK, 11, lever(), 12, dust(), 13, dust(), 14, dust(), 15, dust());
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> pull(helper, BLOCK, 11))
			.thenWaitUntil(() -> {
				helper.assertTrue(helper.getBlockState(east).getValue(RedStoneWireBlock.POWER) > 0, "big dust got nothing");
				helper.assertBlockProperty(east.east(), RedstoneLampBlock.LIT, true);
			})
			.thenIdle(10)
			.thenExecute(() -> pull(helper, BLOCK, 11))
			.thenWaitUntil(() -> {
				helper.assertValueEqual(helper.getBlockState(east).getValue(RedStoneWireBlock.POWER), 0, "big dust power");
				helper.assertValueEqual(at(helper, BLOCK, 15, 0).getValue(RedStoneWireBlock.POWER), 0, "little dust power");
				helper.assertBlockProperty(east.east(), RedstoneLampBlock.LIT, false);
			})
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleTorchTurnsOffAndRepeaterPassesOn(GameTestHelper helper) {
		floor(helper);
		// Dust runs into a little stone and turns off the torch on its other side. A repeater passes on what the torch gives.
		BlockState torch = Blocks.REDSTONE_WALL_TORCH.defaultBlockState().setValue(RedstoneTorchBlock.LIT, true)
			.setValue(net.minecraft.world.level.block.RedstoneWallTorchBlock.FACING, Direction.EAST);
		BlockState repeater = Blocks.REPEATER.defaultBlockState().setValue(net.minecraft.world.level.block.RepeaterBlock.FACING, Direction.WEST);
		build(helper, BLOCK, 2, lever(), 3, dust(), 4, Blocks.STONE.defaultBlockState(), 5, torch, 6, dust(), 7, repeater, 8, lamp());
		helper.startSequence()
			.thenWaitUntil(() -> expectLamp(helper, BLOCK, 8, true))
			.thenExecute(() -> pull(helper, BLOCK, 2))
			.thenWaitUntil(() -> {
				helper.assertFalse(at(helper, BLOCK, 5, 0).getValue(RedstoneTorchBlock.LIT), "torch still on");
				expectLamp(helper, BLOCK, 8, false);
			})
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littlePistonPushesALittleBlock(GameTestHelper helper) {
		floor(helper);
		BlockState piston = Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST);
		build(helper, BLOCK, 4, lever(), 5, piston, 6, Blocks.OAK_PLANKS.defaultBlockState());
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> pull(helper, BLOCK, 4))
			.thenWaitUntil(() -> {
				helper.assertTrue(at(helper, BLOCK, 6, 0).is(Blocks.PISTON_HEAD), "no piston head, but " + at(helper, BLOCK, 6, 0));
				helper.assertTrue(at(helper, BLOCK, 7, 0).is(Blocks.OAK_PLANKS), "not pushed");
			})
			.thenIdle(10)
			.thenExecute(() -> pull(helper, BLOCK, 4))
			.thenWaitUntil(() -> {
				helper.assertTrue(at(helper, BLOCK, 6, 0).isAir(), "head still out");
				helper.assertTrue(at(helper, BLOCK, 7, 0).is(Blocks.OAK_PLANKS), "planks gone");
			})
			.thenSucceed();
	}

	/** What a big block is made of stays put. */
	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littlePistonCannotPushMoreThanTwelve(GameTestHelper helper) {
		floor(helper);
		BlockState piston = Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.DOWN);
		build(helper, BLOCK, new BlockPos(5, 0, 8), piston, new BlockPos(4, 0, 8), lever());
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> pull(helper, BLOCK, 4))
			.thenIdle(20)
			.thenExecute(() -> {
				helper.assertFalse(at(helper, BLOCK, 5, 0).getValue(PistonBaseBlock.EXTENDED), "pushed a whole column of stone");
				helper.assertBlockPresent(Blocks.STONE, BLOCK.below());
			})
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void tinyThingsPressLittlePlates(GameTestHelper helper) {
		floor(helper);
		build(helper, BLOCK, 4, Blocks.OAK_PRESSURE_PLATE.defaultBlockState(), 5, dust(), 6, lamp());
		Vec3 plate = helper.absoluteVec(Testing.pixel(BLOCK, 4.5, 0.2, 8.5));
		ItemEntity item = new ItemEntity(helper.getLevel(), plate.x, plate.y, plate.z, TinyItem.shrink(new ItemStack(Items.STICK)), 0, 0, 0);
		item.setNoGravity(true);
		item.setNeverPickUp();
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> helper.getLevel().addFreshEntity(item))
			.thenWaitUntil(() -> expectLamp(helper, BLOCK, 6, true))
			.thenExecute(item::discard)
			.thenWaitUntil(() -> expectLamp(helper, BLOCK, 6, false))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleDustFallsOffWithItsFloor(GameTestHelper helper) {
		floor(helper);
		build(helper, BLOCK, 5, dust());
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				helper.assertTrue(at(helper, BLOCK, 5, 0).is(Blocks.REDSTONE_WIRE), "no dust to begin with");
				helper.setBlock(BLOCK.below(), Blocks.AIR);
			})
			.thenWaitUntil(() -> {
				helper.assertFalse(at(helper, BLOCK, 5, 0).is(Blocks.REDSTONE_WIRE), "dust still there");
				helper.assertFalse(
					helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(1.5)).isEmpty(), "nothing dropped"
				);
			})
			.thenSucceed();
	}

	/** Placing by hand: dust and a lever, as a tiny player does it. */
	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void tinyPlayersLayRedstone(GameTestHelper helper) {
		floor(helper);
		BlockPos floor = BLOCK.below();
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 5.5, 0, 6.0), Items.AIR);
		Testing.hold(player, Items.REDSTONE, 2);
		Testing.rightClick(player, Testing.hit(helper, floor, Direction.UP, 4.5, 16, 8.5));
		Testing.rightClick(player, Testing.hit(helper, floor, Direction.UP, 5.5, 16, 8.5));
		Testing.hold(player, Items.LEVER, 1);
		Testing.rightClick(player, Testing.hit(helper, floor, Direction.UP, 3.5, 16, 8.5));
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> {
				helper.assertTrue(at(helper, BLOCK, 4, 0).is(Blocks.REDSTONE_WIRE), "no dust, but " + at(helper, BLOCK, 4, 0));
				helper.assertTrue(at(helper, BLOCK, 3, 0).is(Blocks.LEVER), "no lever");
				pull(helper, BLOCK, 3);
			})
			.thenWaitUntil(() -> helper.assertValueEqual(at(helper, BLOCK, 5, 0).getValue(RedStoneWireBlock.POWER), 14, "power"))
			.thenSucceed();
	}
}
