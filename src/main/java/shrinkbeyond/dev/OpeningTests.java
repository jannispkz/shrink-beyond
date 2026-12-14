package shrinkbeyond.dev;

import static shrinkbeyond.dev.Testing.EMPTY;
import static shrinkbeyond.dev.Testing.pixel;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.play.PixelActions;

@GameTestNamespace(ShrinkBeyond.ID)
public class OpeningTests {
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	private static final float SOUTH = 0.0F;
	private static final float NORTH = 180.0F;

	/** Whether a tiny player at this spot, in pixels from the corner of the block, is clear of everything. */
	private static boolean fits(GameTestHelper helper, ServerPlayer player, double x, double y, double z) {
		Testing.move(helper, player, pixel(BLOCK, x, y, z));
		return helper.getLevel().noCollision(player);
	}

	/** Where a player is, in pixels from the corner of the block. */
	private static double x(GameTestHelper helper, ServerPlayer player) {
		return (player.getX() - helper.absolutePos(BLOCK).getX()) * 16;
	}

	private static double y(GameTestHelper helper, ServerPlayer player) {
		return (player.getY() - helper.absolutePos(BLOCK).getY()) * 16;
	}

	private static double z(GameTestHelper helper, ServerPlayer player) {
		return (player.getZ() - helper.absolutePos(BLOCK).getZ()) * 16;
	}

	private static String at(GameTestHelper helper, ServerPlayer player) {
		return " (at " + x(helper, player) + ", " + y(helper, player) + ", " + z(helper, player) + ")";
	}

	/** Lets a player live for a while, holding forward and jump or not. */
	private static void play(ServerPlayer player, int ticks, float yaw, boolean forward, boolean jump) {
		player.setYRot(yaw);
		player.setYHeadRot(yaw);
		for (int i = 0; i < ticks; i++) {
			player.zza = forward ? 1.0F : 0.0F;
			player.setJumping(jump);
			player.doTick();
		}
		player.zza = 0.0F;
		player.setJumping(false);
	}

	private static void floor(GameTestHelper helper, int y) {
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
			}
		}
	}

	/** Puts a block there without letting it react to what is around it. */
	private static void set(GameTestHelper helper, BlockPos pos, BlockState state) {
		helper.getLevel().setBlock(helper.absolutePos(pos), state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
	}

	@GameTest(structure = EMPTY)
	public static void walkUnderAndBetweenRails(GameTestHelper helper) {
		set(helper, BLOCK, Blocks.OAK_FENCE.defaultBlockState().setValue(FenceBlock.EAST, true).setValue(FenceBlock.WEST, true));
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 3, 0, 8), Items.AIR);
		helper.assertTrue(fits(helper, player, 3, 0, 8), "under the rails");
		helper.assertTrue(fits(helper, player, 3, 9.5, 8), "between the rails");
		helper.assertTrue(fits(helper, player, 8, 0, 5), "next to the post");
		helper.assertFalse(fits(helper, player, 3, 6.5, 8), "not through a rail");
		helper.assertFalse(fits(helper, player, 8, 0, 8), "not through the post");
		ServerPlayer big = Testing.survivor(helper, pixel(BLOCK, 3, 0, 8), Items.AIR);
		helper.assertFalse(helper.getLevel().noCollision(big), "big players still bump into fences");

		floor(helper, 1);
		Testing.move(helper, player, pixel(BLOCK, 3, 0, 3));
		play(player, 100, SOUTH, true, false);
		helper.assertTrue(z(helper, player) > 12, "walk right under the fence" + at(helper, player));
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void walkUnderAClosedGate(GameTestHelper helper) {
		BlockState gate = Blocks.OAK_FENCE_GATE.defaultBlockState();
		set(helper, BLOCK, gate);
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 4, 0, 8), Items.AIR);
		helper.assertTrue(fits(helper, player, 4, 0, 8), "under the gate");
		helper.assertTrue(fits(helper, player, 4, 9.5, 8), "between its bars");
		helper.assertFalse(fits(helper, player, 4, 7, 8), "not through a bar");
		helper.assertFalse(fits(helper, player, 8, 8, 8), "not through the middle");
		set(helper, BLOCK, gate.setValue(FenceGateBlock.IN_WALL, true));
		helper.assertTrue(fits(helper, player, 4, 6.5, 8), "in a wall the bars are lower");
		set(helper, BLOCK, gate.setValue(FenceGateBlock.FACING, Direction.EAST));
		helper.assertFalse(fits(helper, player, 8, 7, 4), "turned, the bars run the other way");
		helper.assertTrue(fits(helper, player, 4, 7, 8), "turned, the sides are free");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void squeezeBetweenIronBars(GameTestHelper helper) {
		BlockState across = Blocks.IRON_BARS.defaultBlockState().setValue(IronBarsBlock.EAST, true).setValue(IronBarsBlock.WEST, true);
		set(helper, BLOCK, across);
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 5.5, 0, 8), Items.AIR);
		helper.assertTrue(fits(helper, player, 5.5, 0, 8), "between two bars");
		helper.assertTrue(fits(helper, player, 10.5, 5, 8), "and further along");
		helper.assertFalse(fits(helper, player, 3, 0, 8), "not through a bar");
		helper.assertFalse(fits(helper, player, 10.5, 2, 8), "not through the cross piece");
		set(helper, BLOCK, Blocks.IRON_BARS.defaultBlockState().setValue(IronBarsBlock.NORTH, true).setValue(IronBarsBlock.SOUTH, true));
		// From north to south the picture runs backwards.
		helper.assertTrue(fits(helper, player, 8, 5, 5.5), "between two bars, turned");
		helper.assertFalse(fits(helper, player, 8, 2, 5.5), "not through the cross piece, turned");

		set(helper, BLOCK, across);
		floor(helper, 1);
		Testing.move(helper, player, pixel(BLOCK, 5.5, 0, 3));
		play(player, 100, SOUTH, true, false);
		helper.assertTrue(z(helper, player) > 12, "walk between the bars" + at(helper, player));
		helper.succeed();
	}

	/** Every door and trapdoor with holes only ever loses pixels, in every way it can hang. */
	@GameTest(structure = EMPTY)
	public static void everyHoledDoorKeepsItsPlace(GameTestHelper helper) {
		int doors = 0;
		int trapdoors = 0;
		for (Block block : net.minecraft.core.registries.BuiltInRegistries.BLOCK) {
			for (BlockState state : block.getStateDefinition().getPossibleStates()) {
				if (!(block instanceof DoorBlock || block instanceof TrapDoorBlock) || TinyShapes.of(state) == null) {
					continue;
				}
				VoxelShape shape = TinyShapes.of(state);
				helper.assertFalse(Shapes.joinIsNotEmpty(shape, TinyShapes.normal(state), BooleanOp.ONLY_FIRST), "grew: " + state);
				helper.assertTrue(Shapes.joinIsNotEmpty(TinyShapes.normal(state), shape, BooleanOp.ONLY_FIRST), "no holes: " + state);
				if (block instanceof DoorBlock) {
					doors++;
				} else {
					trapdoors++;
				}
			}
		}
		// 14 doors, of which acacia and cherry have holes in both halves, and 17 trapdoors.
		helper.assertValueEqual(doors, (14 + 2) * 4 * 2 * 2 * 2, "holed door states");
		helper.assertValueEqual(trapdoors, 17 * 4 * 2 * 2 * 2 * 2, "holed trapdoor states");
		helper.succeed();
	}

	private static BlockState door(Direction facing, DoorHingeSide hinge, boolean open, DoubleBlockHalf half) {
		return Blocks.OAK_DOOR.defaultBlockState()
			.setValue(DoorBlock.FACING, facing).setValue(DoorBlock.HINGE, hinge).setValue(DoorBlock.OPEN, open).setValue(DoorBlock.HALF, half);
	}

	@GameTest(structure = EMPTY)
	public static void doorWindowsAreOpen(GameTestHelper helper) {
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, 0, 8), Items.AIR);
		for (Direction facing : Direction.Plane.HORIZONTAL) {
			for (DoorHingeSide hinge : DoorHingeSide.values()) {
				for (boolean open : new boolean[] {false, true}) {
					BlockState upper = door(facing, hinge, open, DoubleBlockHalf.UPPER);
					set(helper, BLOCK, upper);
					VoxelShape panel = TinyShapes.normal(upper);
					boolean alongX = panel.max(Direction.Axis.X) - panel.min(Direction.Axis.X) > 0.5;
					double middle = (panel.min(alongX ? Direction.Axis.Z : Direction.Axis.X) + panel.max(alongX ? Direction.Axis.Z : Direction.Axis.X)) * 8;
					helper.assertTrue(fits(helper, player, alongX ? 5 : middle, 10.5, alongX ? middle : 5), "through the window of " + upper);
					helper.assertFalse(fits(helper, player, alongX ? 8 : middle, 10.5, alongX ? middle : 8), "not through the wood of " + upper);
				}
			}
		}
		set(helper, BLOCK, door(Direction.NORTH, DoorHingeSide.LEFT, false, DoubleBlockHalf.LOWER));
		helper.assertFalse(fits(helper, player, 5, 10.5, 14.5), "the lower half has no window");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void climbThroughADoorWindow(GameTestHelper helper) {
		floor(helper, 1);
		set(helper, BLOCK, door(Direction.NORTH, DoorHingeSide.LEFT, false, DoubleBlockHalf.LOWER));
		set(helper, BLOCK.above(), door(Direction.NORTH, DoorHingeSide.LEFT, false, DoubleBlockHalf.UPPER));
		// This door closes the south side of its block.
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 5, 0, 18), Items.AIR);
		int ticks = 0;
		while (z(helper, player) > 12 && ticks++ < 300) {
			play(player, 1, NORTH, true, false);
		}
		helper.assertTrue(z(helper, player) <= 12, "through the door" + at(helper, player));
		helper.assertTrue(y(helper, player) > 16, "by way of the window" + at(helper, player));
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void trapdoorHoles(GameTestHelper helper) {
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, 0, 8), Items.AIR);
		for (Direction facing : Direction.Plane.HORIZONTAL) {
			for (Half half : Half.values()) {
				BlockState closed = Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, facing).setValue(TrapDoorBlock.HALF, half);
				set(helper, BLOCK, closed);
				double height = half == Half.TOP ? 13.5 : 0.5;
				helper.assertTrue(fits(helper, player, 4.5, height, 4.5), "through a hole of " + closed);
				helper.assertFalse(fits(helper, player, 8, height, 8), "not through the middle of " + closed);

				BlockState open = closed.setValue(TrapDoorBlock.OPEN, true);
				set(helper, BLOCK, open);
				Direction back = facing.getOpposite();
				double x = back.getAxis() == Direction.Axis.X ? 8 + back.getStepX() * 6.5 : 4.5;
				double z = back.getAxis() == Direction.Axis.Z ? 8 + back.getStepZ() * 6.5 : 4.5;
				helper.assertTrue(fits(helper, player, x, 3.5, z), "through a hole of " + open);
				helper.assertFalse(fits(helper, player, x, 7, z), "not through the wood of " + open);
			}
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void inAndOutOfATrapdoorHole(GameTestHelper helper) {
		floor(helper, 1);
		set(helper, BLOCK, Blocks.OAK_TRAPDOOR.defaultBlockState());
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 4.5, 3.2, 4.5), Items.AIR);
		play(player, 100, SOUTH, false, false);
		helper.assertTrue(y(helper, player) < 0.5, "down the hole" + at(helper, player));
		int ticks = 0;
		while (!(player.onGround() && y(helper, player) > 2.9) && ticks++ < 150) {
			play(player, 1, SOUTH, true, false);
		}
		helper.assertTrue(Math.abs(y(helper, player) - 3.0) < 0.01, "and out again, onto it" + at(helper, player));
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void intoLeavesAndRoots(GameTestHelper helper) {
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, 4, 8), Items.AIR);
		ServerPlayer big = Testing.survivor(helper, pixel(BLOCK, 8, 4, 8), Items.AIR);
		for (Block block : new Block[] {
			Blocks.OAK_LEAVES, Blocks.CHERRY_LEAVES, Blocks.AZALEA_LEAVES, Blocks.MANGROVE_ROOTS
		}) {
			helper.setBlock(BLOCK, block);
			helper.assertTrue(fits(helper, player, 8, 4, 8), "inside " + block);
			helper.assertTrue(player.onClimbable(), "something to hold in " + block);
			helper.assertFalse(player.isInWall(), "air in " + block);
			Testing.move(helper, player, pixel(BLOCK, 8, 16, 8));
			helper.assertFalse(helper.getLevel().noCollision(player, player.getBoundingBox().move(0, -0.01, 0)), "stand on " + block);
			player.setShiftKeyDown(true);
			helper.assertTrue(helper.getLevel().noCollision(player, player.getBoundingBox().move(0, -0.01, 0)), "sneak into " + block);
			player.setShiftKeyDown(false);
			helper.assertFalse(helper.getLevel().noCollision(big), "big players still bump into " + block);
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void noFallingThroughATree(GameTestHelper helper) {
		BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
		helper.setBlock(BLOCK, leaves);
		// Nothing but air below.
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, 5, 8), Items.AIR);
		player.setOnGround(false);
		play(player, 60, SOUTH, false, false);
		helper.assertTrue(Math.abs(y(helper, player) - 5) < 0.5, "stays put" + at(helper, player));
		play(player, 20, SOUTH, false, true);
		helper.assertTrue(y(helper, player) > 7, "climbs" + at(helper, player));
		double high = y(helper, player);
		player.setShiftKeyDown(true);
		play(player, 10, SOUTH, false, false);
		player.setShiftKeyDown(false);
		helper.assertTrue(y(helper, player) < high - 1, "sinks when sneaking" + at(helper, player));

		// Out of the top, and onto it.
		Testing.move(helper, player, pixel(BLOCK, 8, 12, 8));
		int ticks = 0;
		while (y(helper, player) < 16 && ticks++ < 60) {
			play(player, 1, SOUTH, false, true);
		}
		play(player, 30, SOUTH, false, false);
		helper.assertTrue(Math.abs(y(helper, player) - 16) < 0.01, "on top" + at(helper, player));
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void pointingFromInsideLeaves(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.OAK_LEAVES);
		helper.setBlock(BLOCK.south(), Blocks.STONE);
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, 4, 13), Items.AIR);
		player.setYHeadRot(SOUTH);
		HitResult hit = player.pick(0.3, 1.0F, false);
		helper.assertTrue(hit instanceof BlockHitResult block && block.getBlockPos().equals(helper.absolutePos(BLOCK.south())), "the stone behind the leaves");
		Testing.move(helper, player, pixel(BLOCK.north(), 8, 4, 13));
		hit = player.pick(0.3, 1.0F, false);
		helper.assertTrue(hit instanceof BlockHitResult block && block.getBlockPos().equals(helper.absolutePos(BLOCK)), "leaves from outside");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void dugLeavesStayLeaves(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.OAK_LEAVES);
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, 16, 8), Items.AIR);
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(8, 15, 8), 1));
		helper.assertTrue(helper.getBlockState(BLOCK).getBlock() instanceof PixelBlock, "dug leaves turn into pixels");
		helper.assertTrue(fits(helper, player, 3, 4, 3), "still room between the leaves");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void climbAChain(GameTestHelper helper) {
		floor(helper, 1);
		for (int up = 0; up < 3; up++) {
			helper.setBlock(BLOCK.above(up), Blocks.IRON_CHAIN.defaultBlockState().setValue(ChainBlock.AXIS, Direction.Axis.Y));
		}
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, 0, 6.2), Items.AIR);
		helper.assertTrue(player.onClimbable(), "right at the chain");
		Testing.move(helper, player, pixel(BLOCK, 8, 0, 5));
		helper.assertFalse(player.onClimbable(), "not a pixel away from it");
		ServerPlayer big = Testing.survivor(helper, pixel(BLOCK, 8, 0, 1), Items.AIR);
		helper.assertFalse(big.onClimbable(), "big players cannot climb chains");

		Testing.move(helper, player, pixel(BLOCK, 8, 0, 6.2));
		play(player, 40, SOUTH, true, false);
		double high = y(helper, player);
		// As fast for their size as anyone goes up a ladder: 0.1176 of a block a tick.
		helper.assertTrue(high > 4.2 && high < 5.2, "no faster than up a ladder" + at(helper, player));
		play(player, 120, SOUTH, true, false);
		helper.assertTrue(y(helper, player) > 16, "up the chain" + at(helper, player));
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void walkTheString(GameTestHelper helper) {
		BlockState string = Blocks.TRIPWIRE.defaultBlockState().setValue(TripWireBlock.NORTH, true).setValue(TripWireBlock.SOUTH, true);
		for (int south = -1; south <= 1; south++) {
			set(helper, BLOCK.south(south), string);
		}
		// Nothing but air below.
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, 4, 2), Items.AIR);
		player.setOnGround(false);
		play(player, 40, SOUTH, false, false);
		helper.assertTrue(Math.abs(y(helper, player) - 1.5) < 0.01, "lands on the string" + at(helper, player));
		play(player, 60, SOUTH, true, false);
		helper.assertTrue(z(helper, player) > 10 && Math.abs(y(helper, player) - 1.5) < 0.01, "walks along it" + at(helper, player));
		player.setShiftKeyDown(true);
		play(player, 60, -90.0F, true, false);
		player.setShiftKeyDown(false);
		helper.assertTrue(Math.abs(y(helper, player) - 1.5) < 0.01, "sneaking you do not fall off" + at(helper, player));
		play(player, 40, -90.0F, true, false);
		helper.assertTrue(y(helper, player) < 0, "otherwise you do" + at(helper, player));
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void hopOntoTheString(GameTestHelper helper) {
		floor(helper, 1);
		set(helper, BLOCK, Blocks.TRIPWIRE.defaultBlockState().setValue(TripWireBlock.NORTH, true).setValue(TripWireBlock.SOUTH, true));
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 6, 0, 8), Items.AIR);
		helper.assertTrue(fits(helper, player, 8, 0, 8), "string is no wall");
		Testing.move(helper, player, pixel(BLOCK, 7, 0, 8));
		int ticks = 0;
		while (y(helper, player) < 1.6 && ticks++ < 20) {
			play(player, 1, -90.0F, false, true);
		}
		while (x(helper, player) < 8 && ticks++ < 40) {
			play(player, 1, -90.0F, true, false);
		}
		play(player, 20, -90.0F, false, false);
		helper.assertTrue(Math.abs(y(helper, player) - 1.5) < 0.01, "up on the string" + at(helper, player));

		// Walking at it with the jump key down gets them up too.
		Testing.move(helper, player, pixel(BLOCK, 5, 0, 8));
		player.setDeltaMovement(Vec3.ZERO);
		ticks = 0;
		while (!(player.onGround() && y(helper, player) > 1.4) && ticks++ < 60) {
			play(player, 1, -90.0F, x(helper, player) < 7.5, x(helper, player) > 6.5);
		}
		play(player, 20, -90.0F, false, false);
		helper.assertTrue(Math.abs(y(helper, player) - 1.5) < 0.01, "and from a walk" + at(helper, player));
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void doorsDoNotChoke(GameTestHelper helper) {
		set(helper, BLOCK, Blocks.OAK_TRAPDOOR.defaultBlockState());
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, 0, 8), Items.AIR);
		helper.assertFalse(player.isInWall(), "a trapdoor around your head is harmless");
		helper.setBlock(BLOCK, Blocks.STONE);
		helper.assertTrue(player.isInWall(), "stone is not");
		helper.succeed();
	}
}
