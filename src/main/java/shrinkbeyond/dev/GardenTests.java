package shrinkbeyond.dev;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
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

/** Little fields: hoeing, water, seeds, bone meal and the harvest. */
@GameTestHolder(ShrinkBeyond.ID)
public class GardenTests {
	private static final String EMPTY = Testing.EMPTY;
	/** The air above the ground. Pixels of the ground are at height -1 from here. */
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	private static final BlockPos GROUND = BLOCK.below();
	private static final int TIMEOUT = 1200;
	private static final String FAST = "fastgrowth";
	private static final String RAIN = "gardenrain";

	private static void ground(GameTestHelper helper, Block block) {
		for (int x = 0; x < 5; x++) {
			helper.setBlock(new BlockPos(x, 1, 2), block);
		}
	}

	private static void build(GameTestHelper helper, Object... at) {
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		BlockPos origin = helper.absolutePos(BLOCK);
		BlockPos first = new BlockPos(origin.getX() * 16, origin.getY() * 16, origin.getZ() * 16);
		for (int i = 0; i < at.length; i += 2) {
			pixels.set(first.offset((BlockPos) at[i]), Pixel.built((BlockState) at[i + 1]));
		}
		pixels.updateNeighbours();
		helper.assertTrue(pixels.write(), "could not build");
	}

	private static Pixel at(GameTestHelper helper, BlockPos block, int x, int y) {
		return Pixels.read(helper.getLevel(), helper.absolutePos(block)).pixel(x, y, 8);
	}

	private static BlockState farmland() {
		return Blocks.FARMLAND.defaultBlockState();
	}

	private static BlockState wheat(int age) {
		return Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, age);
	}

	private static ServerPlayer farmer(GameTestHelper helper, double x) {
		return Testing.tiny(helper, Testing.pixel(BLOCK, x, 0, 6.0), Items.AIR);
	}

	/** What the game does now and then to a pixel, done right away. */
	private static void randomTick(GameTestHelper helper, BlockPos block, int x, int y) {
		ServerLevel hidden = helper.getLevel().getServer().getLevel(Hidden.WORLD);
		BlockPos at = Hidden.of(helper.getLevel().dimension(), helper.absolutePos(block), PixelGrid.index(x, y, 8));
		hidden.getBlockState(at).randomTick(hidden, at, hidden.random);
	}

	private static void dig(GameTestHelper helper, ServerPlayer player, BlockPos block, int x, int y) {
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(block), PixelGrid.index(x, y, 8), 1));
	}

	private static void expectHeld(GameTestHelper helper, ServerPlayer player, Item item) {
		ItemStack held = player.getMainHandItem();
		helper.assertTrue(TinyItem.isTiny(held) && TinyItem.grow(held).is(item), "holding " + TinyItem.grow(held));
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void tinyFarmersTillSowFeedAndReap(GameTestHelper helper) {
		ground(helper, Blocks.GRASS_BLOCK);
		ServerPlayer player = farmer(helper, 4.5);
		Testing.hold(player, Items.WOODEN_HOE, 1);
		Testing.rightClick(player, Testing.hit(helper, GROUND, Direction.UP, 4.5, 16, 8.5));
		helper.assertTrue(at(helper, GROUND, 4, 15).state().is(Blocks.FARMLAND), "not tilled, but " + at(helper, GROUND, 4, 15).state());
		helper.assertTrue(at(helper, GROUND, 5, 15).state().is(Blocks.GRASS_BLOCK), "tilled more than one pixel");
		helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 1, "wear on the hoe");

		Testing.hold(player, Items.WHEAT_SEEDS, 1);
		Testing.rightClick(player, Testing.hit(helper, GROUND, Direction.UP, 4.5, 15.9375, 8.5));
		helper.assertTrue(at(helper, BLOCK, 4, 0).state() == wheat(0), "no wheat, but " + at(helper, BLOCK, 4, 0).state());
		helper.assertTrue(player.getMainHandItem().isEmpty(), "seed not used up");

		GameTestSequence sequence = helper.startSequence().thenIdle(5);
		sequence.thenExecute(() -> Testing.hold(player, Items.BONE_MEAL, 20));
		for (int i = 0; i < 6; i++) {
			sequence.thenExecute(() -> Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 4.5, 0.125, 8.5))).thenIdle(3);
		}
		sequence.thenExecute(() -> {
			helper.assertTrue(at(helper, BLOCK, 4, 0).state() == wheat(7), "not ripe, but " + at(helper, BLOCK, 4, 0).state());
			int used = 20 - player.getMainHandItem().getCount();
			helper.assertTrue(used >= 2 && used <= 4, "bone meal used: " + used);
			dig(helper, player, BLOCK, 4, 0);
		}).thenWaitUntil(() -> helper.assertValueEqual(Testing.tinyCount(player, Items.WHEAT), 1, "tiny wheat")).thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void diggingTheSoilBringsInTheCrop(GameTestHelper helper) {
		ground(helper, Blocks.DIRT);
		build(helper, new BlockPos(4, -1, 8), farmland(), new BlockPos(4, 0, 8), wheat(7));
		ServerPlayer player = farmer(helper, 4.5);
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> dig(helper, player, GROUND, 4, 15))
			.thenWaitUntil(() -> {
				helper.assertTrue(at(helper, GROUND, 4, 15).isAir(), "soil still there");
				helper.assertValueEqual(Testing.tinyCount(player, Items.WHEAT), 1, "tiny wheat");
				helper.assertValueEqual(Testing.tinyCount(player, Items.DIRT), 1, "tiny dirt");
			})
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void aDropOfWaterKeepsSoilWet(GameTestHelper helper) {
		ground(helper, Blocks.DIRT);
		// A hole for the water next to the field, with ground all around it.
		build(helper, new BlockPos(4, -1, 8), farmland(), new BlockPos(4, 0, 8), wheat(0), new BlockPos(6, -1, 8), Blocks.AIR.defaultBlockState());
		ServerPlayer player = farmer(helper, 6.5);
		Testing.hold(player, Items.WATER_BUCKET, 1);
		Testing.rightClick(player, Testing.hit(helper, GROUND, Direction.UP, 6.5, 15, 8.5));
		helper.assertTrue(at(helper, GROUND, 6, 15).state().is(Blocks.WATER), "no water, but " + at(helper, GROUND, 6, 15).state());
		expectHeld(helper, player, Items.BUCKET);
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> randomTick(helper, GROUND, 4, 15))
			.thenWaitUntil(() -> helper.assertValueEqual(at(helper, GROUND, 4, 15).state().getValue(FarmBlock.MOISTURE), 7, "moisture"))
			.thenIdle(20)
			.thenExecute(() -> {
				helper.assertTrue(at(helper, GROUND, 6, 15).state().is(Blocks.WATER), "water gone");
				helper.assertTrue(at(helper, BLOCK, 6, 0).isAir() && at(helper, BLOCK, 4, 0).state().is(Blocks.WHEAT), "water came up");
				// And back into the bucket, looking through the water at the ground under it.
				player.lookAt(EntityAnchorArgument.Anchor.EYES, helper.absoluteVec(Testing.pixel(BLOCK, 6.5, 0, 8.5)));
				Testing.rightClick(player, Testing.hit(helper, GROUND, Direction.UP, 6.5, 15, 8.5));
				helper.assertTrue(at(helper, GROUND, 6, 15).isAir(), "water left");
				expectHeld(helper, player, Items.WATER_BUCKET);
			})
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void drySoilWithNothingOnItTurnsToDirt(GameTestHelper helper) {
		ground(helper, Blocks.DIRT);
		build(helper, new BlockPos(4, -1, 8), farmland(), new BlockPos(10, -1, 8), Blocks.AIR.defaultBlockState());
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> randomTick(helper, GROUND, 4, 15))
			.thenWaitUntil(() -> {
				Pixel soil = at(helper, GROUND, 4, 15);
				helper.assertTrue(soil == Pixel.natural(Blocks.DIRT.defaultBlockState()), "still " + soil.state());
			})
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleBucketsFillFromBigWater(GameTestHelper helper) {
		ground(helper, Blocks.STONE);
		BlockPos pond = BLOCK.east();
		helper.setBlock(pond, Blocks.WATER);
		ServerPlayer player = farmer(helper, 13.5);
		Testing.hold(player, Items.BUCKET, 1);
		Vec3 water = helper.absoluteVec(Testing.pixel(pond, 2, 4, 6));
		player.lookAt(EntityAnchorArgument.Anchor.EYES, water);
		player.gameMode.useItem(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
		expectHeld(helper, player, Items.WATER_BUCKET);
		helper.assertBlockPresent(Blocks.WATER, pond);
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleSugarCaneStandsByADrop(GameTestHelper helper) {
		ground(helper, Blocks.DIRT);
		ServerPlayer player = farmer(helper, 4.5);
		Testing.hold(player, Items.SUGAR_CANE, 2);
		Testing.rightClick(player, Testing.hit(helper, GROUND, Direction.UP, 4.5, 16, 8.5));
		helper.assertTrue(Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).count() == 0, "cane without water");
		// A drop next to the ground the cane stands on.
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		BlockPos soil = helper.absolutePos(GROUND);
		pixels.set(new BlockPos(soil.getX() * 16 + 5, soil.getY() * 16 + 15, soil.getZ() * 16 + 8), Pixel.built(Blocks.WATER.defaultBlockState()));
		// Dirt has pebbles in it, and cane does not stand on one.
		pixels.set(new BlockPos(soil.getX() * 16 + 4, soil.getY() * 16 + 15, soil.getZ() * 16 + 8), Pixel.natural(Blocks.DIRT.defaultBlockState()));
		helper.assertTrue(pixels.write(), "no water");
		Testing.rightClick(player, Testing.hit(helper, GROUND, Direction.UP, 4.5, 16, 8.5));
		helper.assertTrue(at(helper, BLOCK, 4, 0).state().is(Blocks.SUGAR_CANE), "no cane");
		helper.startSequence()
			.thenIdle(20)
			.thenExecute(() -> helper.assertTrue(at(helper, BLOCK, 4, 0).state().is(Blocks.SUGAR_CANE), "cane gone"))
			.thenSucceed();
	}

	/** Big water stands a little lower than its banks, where the cane is. */
	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleSugarCaneStandsByAPond(GameTestHelper helper) {
		ground(helper, Blocks.DIRT);
		helper.setBlock(GROUND.west(), Blocks.WATER);
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		BlockPos soil = helper.absolutePos(GROUND);
		BlockPos edge = new BlockPos(soil.getX() * 16, soil.getY() * 16 + 15, soil.getZ() * 16 + 8);
		pixels.set(edge, Pixel.natural(Blocks.DIRT.defaultBlockState()));
		pixels.set(edge.above(), Pixel.built(Blocks.SUGAR_CANE.defaultBlockState()));
		helper.assertTrue(pixels.write(), "no cane");
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> {
				PixelLevel more = new PixelLevel(helper.getLevel());
				more.set(edge.above(2), Pixel.built(Blocks.SUGAR_CANE.defaultBlockState()));
				more.updateNeighbours();
				helper.assertTrue(more.write(), "no more cane");
			})
			.thenIdle(40)
			.thenExecute(() -> {
				helper.assertTrue(at(helper, BLOCK, 0, 0).state().is(Blocks.SUGAR_CANE), "cane gone");
				// And nothing ran out over the bank.
				helper.assertTrue(at(helper, BLOCK, 0, 1).state().is(Blocks.SUGAR_CANE), "the cane on top is gone");
				// Somebody walks over the pond with Frost Walker.
				helper.setBlock(GROUND.west(), Blocks.FROSTED_ICE);
				helper.assertTrue(Blocks.SUGAR_CANE.defaultBlockState().canSurvive(new PixelLevel(helper.getLevel()), edge.above()), "nothing for cane beside the ice");
			})
			.thenIdle(10)
			.thenExecute(() -> {
				helper.assertTrue(helper.getBlockState(GROUND.west()).is(Blocks.FROSTED_ICE), "thawed");
				helper.assertTrue(at(helper, BLOCK, 0, 0).state().is(Blocks.SUGAR_CANE) && at(helper, BLOCK, 0, 1).state().is(Blocks.SUGAR_CANE), "cane gone with the pond frozen");
			})
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleBambooStartsAsAShoot(GameTestHelper helper) {
		ground(helper, Blocks.DIRT);
		// Big dirt has pebbles in it, and nothing grows on those.
		build(helper, new BlockPos(4, 0, 8), Blocks.DIRT.defaultBlockState(), new BlockPos(9, 0, 8), Blocks.WATER.defaultBlockState(), new BlockPos(8, 0, 8), Blocks.STONE.defaultBlockState(),
			new BlockPos(10, 0, 8), Blocks.STONE.defaultBlockState(), new BlockPos(9, 0, 7), Blocks.STONE.defaultBlockState(), new BlockPos(9, 0, 9), Blocks.STONE.defaultBlockState());
		ServerPlayer player = farmer(helper, 4.5);
		Testing.hold(player, Items.BAMBOO, 3);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 4.5, 1, 8.5));
		helper.assertTrue(at(helper, BLOCK, 4, 1).state().is(Blocks.BAMBOO_SAPLING), "no shoot, but " + at(helper, BLOCK, 4, 1).state());
		helper.assertValueEqual(player.getMainHandItem().getCount(), 2, "bamboo left");
		Testing.rightClick(player, Testing.hit(helper, GROUND, Direction.UP, 9.5, 16, 8.5));
		helper.assertTrue(at(helper, BLOCK, 9, 0).state().is(Blocks.WATER), "planted under water, " + at(helper, BLOCK, 9, 0).state());
		helper.assertValueEqual(player.getMainHandItem().getCount(), 2, "bamboo left after trying that");
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 4.5, 1.9, 8.5));
		helper.startSequence().thenIdle(5).thenExecute(() -> {
			helper.assertTrue(at(helper, BLOCK, 4, 1).state().is(Blocks.BAMBOO), "the shoot is no stalk, but " + at(helper, BLOCK, 4, 1).state());
			helper.assertTrue(at(helper, BLOCK, 4, 2).state().is(Blocks.BAMBOO), "nothing on top, but " + at(helper, BLOCK, 4, 2).state());
		}).thenSucceed();
	}

	@BeforeBatch(batch = ShrinkBeyond.ID + "." + FAST)
	public static void fast(ServerLevel level) {
		level.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(4096, level.getServer());
	}

	@AfterBatch(batch = ShrinkBeyond.ID + "." + FAST)
	public static void usual(ServerLevel level) {
		level.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(3, level.getServer());
	}

	@BeforeBatch(batch = ShrinkBeyond.ID + "." + RAIN)
	public static void rain(ServerLevel level) {
		fast(level);
		level.setWeatherParameters(0, 100000, true, false);
		level.setRainLevel(1.0F);
	}

	@AfterBatch(batch = ShrinkBeyond.ID + "." + RAIN)
	public static void clearUp(ServerLevel level) {
		usual(level);
		level.setWeatherParameters(100000, 0, false, false);
		level.setRainLevel(0.0F);
	}

	/** One bed in the open, one with a roof in the same block, and one with a roof in the block above. */
	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = RAIN, skyAccess = true)
	public static void rainDoesNotGetThroughALittleRoof(GameTestHelper helper) {
		ground(helper, Blocks.STONE);
		BlockState roof = Blocks.OAK_PLANKS.defaultBlockState();
		build(helper, new BlockPos(2, 0, 8), farmland(), new BlockPos(2, 1, 8), wheat(0),
			new BlockPos(6, 0, 8), farmland(), new BlockPos(6, 1, 8), wheat(0), new BlockPos(6, 5, 8), roof,
			new BlockPos(10, 0, 8), farmland(), new BlockPos(10, 1, 8), wheat(0), new BlockPos(10, 20, 8), roof);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertValueEqual(at(helper, BLOCK, 2, 0).state().getValue(FarmBlock.MOISTURE), 7, "moisture in the open"))
			.thenIdle(40)
			.thenExecute(() -> {
				for (int x = 6; x <= 10; x += 4) {
					BlockState soil = at(helper, BLOCK, x, 0).state();
					helper.assertTrue(soil.is(Blocks.FARMLAND) && soil.getValue(FarmBlock.MOISTURE) == 0, "under the roof at " + x + ": " + soil);
				}
			})
			.thenSucceed();
	}

	/** Only the lower half grows, so there is never a third one on top. */
	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = FAST)
	public static void littlePitcherPlantsAreTwoHigh(GameTestHelper helper) {
		ground(helper, Blocks.STONE);
		BlockState plant = Blocks.PITCHER_CROP.defaultBlockState().setValue(PitcherCropBlock.AGE, 3);
		List<Object> garden = new ArrayList<>();
		for (int x = 1; x < 16; x += 2) {
			garden.addAll(List.of(new BlockPos(x, 0, 8), farmland(), new BlockPos(x, 1, 8), plant));
			garden.addAll(List.of(new BlockPos(x, 2, 8), plant.setValue(PitcherCropBlock.HALF, DoubleBlockHalf.UPPER)));
		}
		build(helper, garden.toArray());
		helper.startSequence()
			.thenWaitUntil(() -> {
				for (int x = 1; x < 16; x += 2) {
					helper.assertTrue(at(helper, BLOCK, x, 3).state().isAir(), "a third one on top of " + x);
					BlockState lower = at(helper, BLOCK, x, 1).state();
					helper.assertTrue(lower.is(Blocks.PITCHER_CROP) && lower.getValue(PitcherCropBlock.AGE) == 4, "not ripe at " + x + ", but " + lower);
				}
			})
			.thenExecute(() -> {
				for (int x = 1; x < 16; x += 2) {
					helper.assertTrue(at(helper, BLOCK, x, 2).state().is(Blocks.PITCHER_CROP), "no upper half at " + x);
				}
			})
			.thenSucceed();
	}
}
