package shrinkbeyond.dev;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.interact.Fixtures;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.play.DugBlock;
import shrinkbeyond.play.PixelActions;

/** Digging into levers, doors, rails and the like, and what stops working. */
@GameTestNamespace(ShrinkBeyond.ID)
public class FixtureTests {
	private static final String EMPTY = Testing.EMPTY;
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);

	private interface Which {
		boolean test(int x, int y, int z, BlockState material);
	}

	private static BlockState state(GameTestHelper helper, BlockPos pos) {
		return helper.getLevel().getBlockState(helper.absolutePos(pos));
	}

	/** Digs out every pixel that is picked, for as long as the block is there. */
	private static void cut(GameTestHelper helper, BlockPos pos, Which which) {
		Block block = state(helper, pos).getBlock();
		PixelGrid whole = Fixtures.whole(state(helper, pos));
		for (int i = 0; i < PixelGrid.VOLUME && state(helper, pos).is(block); i++) {
			if (whole.isFilled(i) && which.test(i & 15, i >> 8, i >> 4 & 15, whole.get(i))) {
				Fixtures.dig(helper.getLevel(), new PixelRegion(helper.absolutePos(pos), i, 1), null);
			}
		}
	}

	private static int missing(GameTestHelper helper, BlockPos pos) {
		return Fixtures.whole(state(helper, pos)).count() - Fixtures.pixels(helper.getLevel(), helper.absolutePos(pos), state(helper, pos)).count();
	}

	/** Clicks it with nothing in particular and returns what came of it. */
	private static InteractionResult use(GameTestHelper helper, ServerPlayer player, BlockPos pos) {
		return state(helper, pos).useWithoutItem(helper.getLevel(), player, Testing.hit(helper, pos, Direction.UP, 8, 1, 8));
	}

	private static void lever(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.STONE);
		helper.setBlock(BLOCK, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.POWERED, true));
	}

	@GameTest(structure = EMPTY)
	public static void aLeverWithoutItsHandleStaysAsItIs(GameTestHelper helper) {
		lever(helper);
		ServerPlayer player = Testing.survivor(helper, Vec3.atBottomCenterOf(BLOCK), Items.AIR);
		// One pixel of the handle moves along when it is flipped, and is not enough to jam it.
		boolean[] one = {false};
		cut(helper, BLOCK, (x, y, z, material) -> material.is(Blocks.OAK_PLANKS) && !one[0] && (one[0] = true));
		use(helper, player, BLOCK);
		helper.assertTrue(!state(helper, BLOCK).getValue(LeverBlock.POWERED), "still flips");
		helper.assertValueEqual(missing(helper, BLOCK), 1, "pixels missing after the flip");
		use(helper, player, BLOCK);

		cut(helper, BLOCK, (x, y, z, material) -> material.is(Blocks.OAK_PLANKS));
		helper.assertValueEqual(use(helper, player, BLOCK), InteractionResult.PASS, "using it");
		helper.assertTrue(state(helper, BLOCK).getValue(LeverBlock.POWERED), "stuck on");
		helper.assertValueEqual(helper.getLevel().getSignal(helper.absolutePos(BLOCK), Direction.UP), 15, "redstone");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aButtonNeedsItsKnobAndCanBeMended(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.STONE);
		helper.setBlock(BLOCK, Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.FLOOR));
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8, 3, 8), Items.AIR);
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(8, 1, 8), 1));
		helper.assertValueEqual(missing(helper, BLOCK), 1, "pixels missing");
		helper.assertValueEqual(Testing.tinyCount(player, Items.COBBLESTONE), 1, "tiny cobblestone");

		cut(helper, BLOCK, (x, y, z, material) -> y == 1);
		helper.assertValueEqual(use(helper, player, BLOCK), InteractionResult.PASS, "pressing it without a knob");
		helper.assertTrue(!state(helper, BLOCK).getValue(ButtonBlock.POWERED), "not pressed");

		int before = missing(helper, BLOCK);
		Testing.hold(player, Items.COBBLESTONE, 64);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 8.5, 1, 8.5));
		helper.assertValueEqual(missing(helper, BLOCK), before - 1, "mended pixel");
		helper.assertValueEqual(player.getMainHandItem().getCount(), 63, "pieces left");
		use(helper, player, BLOCK);
		helper.assertTrue(state(helper, BLOCK).getValue(ButtonBlock.POWERED), "a bit of knob is enough to press");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = 100)
	public static void aPlateThatIsMostlyGoneFeelsNothing(GameTestHelper helper) {
		BlockPos holed = BLOCK;
		BlockPos whole = BLOCK.east();
		for (BlockPos pos : List.of(holed, whole)) {
			helper.setBlock(pos.below(), Blocks.STONE);
			helper.setBlock(pos, Blocks.OAK_PRESSURE_PLATE);
		}
		cut(helper, holed, (x, y, z, material) -> x < 9);
		helper.spawn(EntityTypes.ARMOR_STAND, holed);
		helper.spawn(EntityTypes.ARMOR_STAND, whole);
		helper.runAfterDelay(20, () -> {
			helper.assertTrue(state(helper, whole).getValue(PressurePlateBlock.POWERED), "the whole one is down");
			helper.assertTrue(!state(helper, holed).getValue(PressurePlateBlock.POWERED), "the holed one is not");
			helper.succeed();
		});
	}

	private static void door(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.STONE);
		BlockState lower = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST);
		helper.setBlock(BLOCK, lower);
		helper.setBlock(BLOCK.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
	}

	@GameTest(structure = EMPTY)
	public static void aHoleInADoorLetsTinyPlayersThrough(GameTestHelper helper) {
		door(helper);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8, 0, 8), Items.AIR);
		cut(helper, BLOCK, (x, y, z, material) -> y < 4 && z >= 6 && z < 10);
		helper.assertValueEqual(missing(helper, BLOCK), 3 * 4 * 4, "pixels missing");

		BlockPos at = helper.absolutePos(BLOCK);
		boolean blocked = Shapes.joinIsNotEmpty(
			state(helper, BLOCK).getCollisionShape(helper.getLevel(), at, CollisionContext.of(player)),
			Block.box(0, 0, 6, 3, 4, 10), BooleanOp.AND
		);
		helper.assertTrue(!blocked, "open for someone tiny");
		ServerPlayer big = Testing.survivor(helper, Vec3.atBottomCenterOf(BLOCK.east()), Items.AIR);
		helper.assertTrue(
			Shapes.joinIsNotEmpty(
				state(helper, BLOCK).getCollisionShape(helper.getLevel(), at, CollisionContext.of(big)), Block.box(0, 0, 6, 3, 4, 10), BooleanOp.AND
			),
			"still a whole door for everyone else"
		);

		use(helper, player, BLOCK);
		helper.assertTrue(state(helper, BLOCK).getValue(DoorBlock.OPEN), "it still opens");
		helper.assertValueEqual(missing(helper, BLOCK), 3 * 4 * 4, "the hole swung along");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aDoorCutOffItsHingeFallsAndKeepsItsHoles(GameTestHelper helper) {
		door(helper);
		cut(helper, BLOCK, (x, y, z, material) -> z == 0);
		helper.assertBlockPresent(Blocks.OAK_DOOR, BLOCK);
		cut(helper, BLOCK.above(), (x, y, z, material) -> z == 0);
		helper.assertBlockPresent(Blocks.AIR, BLOCK);
		helper.assertBlockPresent(Blocks.AIR, BLOCK.above());

		List<ItemStack> lying = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(2.0)).stream()
			.map(ItemEntity::getItem).toList();
		helper.assertTrue(lying.size() == 1 && lying.getFirst().is(DugBlock.ITEM.get()), "one dug door: " + lying);

		ServerPlayer big = Testing.survivor(helper, Vec3.atBottomCenterOf(BLOCK.west().west()), Items.AIR);
		big.setItemInHand(InteractionHand.MAIN_HAND, lying.getFirst().copy());
		Testing.rightClick(big, Testing.hit(helper, BLOCK.below(), Direction.UP, 8, 16, 8));
		helper.assertBlockPresent(Blocks.OAK_DOOR, BLOCK);
		helper.assertValueEqual(missing(helper, BLOCK), 3 * 16, "holes in the lower half");
		helper.assertValueEqual(missing(helper, BLOCK.above()), 3 * 16, "holes in the upper half");
		helper.assertTrue(big.getMainHandItem().isEmpty(), "it went out of the hand");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aHoledDoorBrokenByHandComesBackAsItIs(GameTestHelper helper) {
		door(helper);
		cut(helper, BLOCK.above(), (x, y, z, material) -> y == 2 && z == 8);
		int holes = missing(helper, BLOCK.above());
		ServerPlayer big = Testing.survivor(helper, Vec3.atBottomCenterOf(BLOCK.west()), Items.AIR);
		big.gameMode.destroyBlock(helper.absolutePos(BLOCK));
		List<ItemStack> lying = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(2.0)).stream()
			.map(ItemEntity::getItem).toList();
		helper.assertTrue(holes > 0 && lying.size() == 1 && lying.getFirst().is(DugBlock.ITEM.get()), "one dug door: " + lying);

		// A new one has no holes.
		door(helper);
		helper.assertValueEqual(missing(helper, BLOCK.above()), 0, "holes in a new door");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = 100)
	public static void cartsStopWhereARailIsCutThrough(GameTestHelper helper) {
		for (int z = 0; z < 5; z++) {
			BlockPos pos = new BlockPos(2, 2, z);
			helper.setBlock(pos.below(), Blocks.STONE);
			helper.setBlock(pos, Blocks.RAIL);
		}
		cut(helper, BLOCK, (x, y, z, material) -> z == 7 && x < 8);
		helper.assertTrue(!Fixtures.hasGap(helper.getLevel(), helper.absolutePos(BLOCK), state(helper, BLOCK)), "one side is not enough");
		cut(helper, BLOCK, (x, y, z, material) -> z == 7);
		helper.assertTrue(Fixtures.hasGap(helper.getLevel(), helper.absolutePos(BLOCK), state(helper, BLOCK)), "cut through");

		AbstractMinecart cart = helper.spawn(EntityTypes.MINECART, new BlockPos(2, 2, 0));
		cart.setDeltaMovement(0, 0, 0.4);
		helper.runAfterDelay(40, () -> {
			double z = cart.getZ() - helper.absolutePos(BLOCK).getZ();
			helper.assertTrue(z > -0.5 && z < 1.0, "stopped in the cut rail, not " + z);
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY, maxTicks = 100)
	public static void aPoweredRailNeedsItsRedstone(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.STONE);
		helper.setBlock(BLOCK, Blocks.POWERED_RAIL);
		helper.setBlock(BLOCK.west(), Blocks.REDSTONE_BLOCK);
		helper.runAfterDelay(5, () -> {
			helper.assertTrue(state(helper, BLOCK).getValue(PoweredRailBlock.POWERED), "powered while whole");
			cut(helper, BLOCK, (x, y, z, material) -> material.is(Blocks.REDSTONE_BLOCK));
			helper.runAfterDelay(5, () -> {
				helper.assertTrue(!state(helper, BLOCK).getValue(PoweredRailBlock.POWERED), "off without redstone");
				helper.setBlock(BLOCK.east(), Blocks.REDSTONE_BLOCK);
				helper.runAfterDelay(5, () -> {
					helper.assertTrue(!state(helper, BLOCK).getValue(PoweredRailBlock.POWERED), "and stays off");
					helper.succeed();
				});
			});
		});
	}

	@GameTest(structure = EMPTY)
	public static void aLeverHandleIsMadeOfStick(GameTestHelper helper) {
		lever(helper);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 3, 0, 3), Items.AIR);
		PixelGrid whole = Fixtures.whole(state(helper, BLOCK));
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			if (whole.get(i).is(Blocks.OAK_PLANKS)) {
				PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), i, 1));
				break;
			}
		}
		helper.assertValueEqual(Testing.tinyCount(player, Items.STICK), 1, "tiny sticks from the handle");
		helper.succeed();
	}

	private static BlockState water(int level) {
		return Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, level);
	}

	@GameTest(structure = EMPTY, maxTicks = 200)
	public static void aCauldronRunsOutDownToItsLowestHole(GameTestHelper helper) {
		helper.setBlock(BLOCK, water(3));
		// Four pixels wide, so that each level takes 25 ticks.
		cut(helper, BLOCK, (x, y, z, material) -> x == 1 && y == 10 && z >= 6 && z < 10);
		helper.runAfterDelay(30, () -> {
			helper.assertTrue(state(helper, BLOCK) == water(3), "half way into a wall is not enough");
			cut(helper, BLOCK, (x, y, z, material) -> x == 0 && y == 10 && z >= 6 && z < 10);
			helper.assertTrue(state(helper, BLOCK) == water(3), "it takes a while");
		});
		helper.runAfterDelay(65, () -> helper.assertTrue(state(helper, BLOCK) == water(2), "pouring: " + state(helper, BLOCK)));
		helper.runAfterDelay(110, () -> {
			helper.assertTrue(state(helper, BLOCK) == water(1), "down to below the hole: " + state(helper, BLOCK));
			cut(helper, BLOCK, (x, y, z, material) -> x >= 7 && x < 9 && y == 3 && z >= 7 && z < 9);
		});
		helper.runAfterDelay(145, () -> {
			helper.assertBlockPresent(Blocks.CAULDRON, BLOCK);
			helper.assertValueEqual(missing(helper, BLOCK), 12, "holes that stayed with it");
			helper.setBlock(BLOCK, Blocks.LAVA_CAULDRON);
		});
		helper.runAfterDelay(170, () -> {
			helper.assertBlockPresent(Blocks.CAULDRON, BLOCK);
			helper.assertValueEqual(missing(helper, BLOCK), 12, "holes after pouring");
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY)
	public static void aCauldronGivesIronAndCanBeMended(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.CAULDRON);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 4, 4, 8), Items.AIR);
		Testing.hold(player, Items.IRON_PICKAXE, 1);
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(1, 4, 8), 1));
		helper.assertValueEqual(missing(helper, BLOCK), 1, "pixels missing");
		helper.assertValueEqual(Testing.tinyCount(player, Items.IRON_INGOT), 1, "tiny iron");

		Testing.hold(player, Items.IRON_INGOT, 1);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.EAST, 1, 4.5, 8.5));
		helper.assertValueEqual(missing(helper, BLOCK), 0, "pixels missing after mending");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aHoledCauldronComesBackWithItsHoles(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.STONE);
		helper.setBlock(BLOCK, water(3));
		cut(helper, BLOCK, (x, y, z, material) -> x == 0 && y == 15 && z == 8);
		helper.assertTrue(state(helper, BLOCK) == water(3), "a nick in the rim lets nothing out");
		ServerPlayer big = Testing.survivor(helper, Vec3.atBottomCenterOf(BLOCK.west()), Items.IRON_PICKAXE);
		big.gameMode.destroyBlock(helper.absolutePos(BLOCK));
		List<ItemStack> lying = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(2.0)).stream()
			.map(ItemEntity::getItem).toList();
		helper.assertTrue(lying.size() == 1 && lying.getFirst().is(DugBlock.ITEM.get()), "one dug cauldron: " + lying);

		big.setItemInHand(InteractionHand.MAIN_HAND, lying.getFirst().copy());
		Testing.rightClick(big, Testing.hit(helper, BLOCK.below(), Direction.UP, 8, 16, 8));
		helper.assertBlockPresent(Blocks.CAULDRON, BLOCK);
		helper.assertValueEqual(missing(helper, BLOCK), 1, "holes after putting it down");
		helper.succeed();
	}

	/** It would be whole again, for as much iron as anybody wants. */
	@GameTest(structure = EMPTY)
	public static void aPistonLeavesAHoledCauldronWhereItIs(GameTestHelper helper) {
		for (BlockPos pos : new BlockPos[] {BLOCK, BLOCK.south(2)}) {
			helper.setBlock(pos, Blocks.CAULDRON);
			helper.setBlock(pos.west(), Blocks.PISTON.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST));
		}
		cut(helper, BLOCK, (x, y, z, material) -> x == 0 && y == 15 && z == 8);
		helper.setBlock(BLOCK.west(2), Blocks.REDSTONE_BLOCK);
		helper.setBlock(BLOCK.south(2).west(2), Blocks.REDSTONE_BLOCK);
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				helper.assertBlockPresent(Blocks.CAULDRON, BLOCK.south(2).east());
				helper.assertBlockPresent(Blocks.CAULDRON, BLOCK);
				helper.assertValueEqual(missing(helper, BLOCK), 1, "holes");
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY)
	public static void theBigCraftingTableIsTooBig(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.CRAFTING_TABLE);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8, 16, 8), Items.AIR);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 8, 16, 8));
		helper.assertTrue(!(player.containerMenu instanceof CraftingMenu), "not for someone tiny");

		ServerPlayer big = Testing.survivor(helper, Vec3.atBottomCenterOf(BLOCK.above()), Items.AIR);
		Testing.rightClick(big, Testing.hit(helper, BLOCK, Direction.UP, 8, 16, 8));
		helper.assertTrue(big.containerMenu instanceof CraftingMenu, "still for everyone else");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aPotIsHollowRightUpToItsRim(GameTestHelper helper) {
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8, 10, 8), Items.AIR);
		for (Block pot : List.of(Blocks.FLOWER_POT, Blocks.POTTED_POPPY)) {
			helper.setBlock(BLOCK, pot);
			for (double x : new double[] {6.5, 8, 9.5}) {
				for (double z : new double[] {6.5, 8, 9.5}) {
					Testing.move(helper, player, Testing.pixel(BLOCK, x, 4, z));
					helper.assertTrue(helper.getLevel().noCollision(player), "room on the soil of " + pot + " at " + x + ", " + z);
				}
			}
			Testing.move(helper, player, Testing.pixel(BLOCK, 8, 3.5, 8));
			helper.assertFalse(helper.getLevel().noCollision(player), "the soil of " + pot + " is solid");
			Testing.move(helper, player, Testing.pixel(BLOCK, 5.5, 4, 8));
			helper.assertFalse(helper.getLevel().noCollision(player), "the rim of " + pot + " is solid");
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aFlowerInAPotIsTooBigToTake(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.STONE);
		helper.setBlock(BLOCK, Blocks.POTTED_POPPY);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8, 0, 3), Items.AIR);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 8.5, 0.5, 5));
		helper.assertTrue(state(helper, BLOCK).is(Blocks.POTTED_POPPY), "with an empty hand");
		Testing.hold(player, Items.FLINT_AND_STEEL, 1);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 8.5, 0.5, 5));
		helper.assertTrue(state(helper, BLOCK).is(Blocks.POTTED_POPPY), "with a lighter");
		Testing.hold(player, Items.OBSIDIAN, 2);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 5.5, 6, 5.5));
		helper.assertTrue(state(helper, BLOCK).is(Blocks.POTTED_POPPY), "with obsidian");

		helper.setBlock(BLOCK, Blocks.FLOWER_POT);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.POPPY));
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 8.5, 0.5, 5));
		helper.assertTrue(state(helper, BLOCK).is(Blocks.FLOWER_POT), "nor can they put one in");

		ServerPlayer big = Testing.survivor(helper, Vec3.atBottomCenterOf(BLOCK.north()), Items.POPPY);
		Testing.rightClick(big, Testing.hit(helper, BLOCK, Direction.NORTH, 8.5, 0.5, 5));
		helper.assertTrue(state(helper, BLOCK).is(Blocks.POTTED_POPPY), "everyone else can");
		big.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		Testing.rightClick(big, Testing.hit(helper, BLOCK, Direction.NORTH, 8.5, 0.5, 5));
		helper.assertTrue(state(helper, BLOCK).is(Blocks.FLOWER_POT), "and take it again");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aPotKeepsItsPlantAsLongAsThereIsSoil(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.STONE);
		helper.setBlock(BLOCK, Blocks.POTTED_POPPY);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8, 4, 8), Items.AIR);
		// The way out of a pot is through its rim.
		for (int y = 4; y < 6; y++) {
			PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(8, y, 5), 1));
		}
		helper.assertValueEqual(missing(helper, BLOCK), 2, "pixels missing");
		helper.assertValueEqual(Testing.tinyCount(player, Items.BRICK), 2, "tiny bricks");
		Testing.move(helper, player, Testing.pixel(BLOCK, 8.5, 4, 5.5));
		helper.assertTrue(helper.getLevel().noCollision(player), "room in the gap");

		// Whoever takes the flower leaves the holes alone.
		ServerPlayer big = Testing.survivor(helper, Vec3.atBottomCenterOf(BLOCK.north()), Items.AIR);
		Testing.rightClick(big, Testing.hit(helper, BLOCK, Direction.NORTH, 8.5, 0.5, 5));
		helper.assertTrue(state(helper, BLOCK).is(Blocks.FLOWER_POT), "taken out");
		helper.assertValueEqual(missing(helper, BLOCK), 2, "pixels missing without a flower");
		Testing.rightClick(big, Testing.hit(helper, BLOCK, Direction.NORTH, 8.5, 0.5, 5));

		helper.setBlock(BLOCK, Blocks.POTTED_POPPY);
		boolean[] one = {false};
		cut(helper, BLOCK, (x, y, z, material) -> material.is(Blocks.DIRT) && (one[0] || !(one[0] = true)));
		helper.assertTrue(state(helper, BLOCK).is(Blocks.POTTED_POPPY), "one pixel of soil holds it");
		cut(helper, BLOCK, (x, y, z, material) -> material.is(Blocks.DIRT));
		helper.assertTrue(state(helper, BLOCK).is(Blocks.FLOWER_POT), "no soil, no flower");
		helper.assertItemEntityPresent(Items.POPPY, BLOCK, 1.0);

		big.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.POPPY));
		Testing.rightClick(big, Testing.hit(helper, BLOCK, Direction.NORTH, 8.5, 0.5, 5));
		helper.assertTrue(state(helper, BLOCK).is(Blocks.FLOWER_POT), "nothing grows without soil");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aPotWithHolesIsPickedUpWithThem(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.STONE);
		helper.setBlock(BLOCK, Blocks.POTTED_POPPY);
		cut(helper, BLOCK, (x, y, z, material) -> y == 5 && z == 5);
		List<ItemStack> drops = Block.getDrops(state(helper, BLOCK), helper.getLevel(), helper.absolutePos(BLOCK), null, null, ItemStack.EMPTY);
		helper.assertValueEqual(drops.size(), 2, "things");
		helper.assertTrue(drops.stream().anyMatch(stack -> stack.is(Items.POPPY)), "the flower");
		ItemStack pot = drops.stream().filter(stack -> stack.is(DugBlock.ITEM.get())).findFirst().orElse(ItemStack.EMPTY);
		helper.assertFalse(pot.isEmpty(), "the pot with its holes");

		helper.setBlock(BLOCK, Blocks.AIR);
		ServerPlayer big = Testing.survivor(helper, Vec3.atBottomCenterOf(BLOCK.north()), Items.AIR);
		big.setItemInHand(InteractionHand.MAIN_HAND, pot);
		Testing.rightClick(big, Testing.hit(helper, BLOCK.below(), Direction.UP, 8, 16, 8));
		helper.assertTrue(state(helper, BLOCK).is(Blocks.FLOWER_POT), "put down again");
		helper.assertValueEqual(missing(helper, BLOCK), 6, "pixels missing");
		helper.succeed();
	}
}
