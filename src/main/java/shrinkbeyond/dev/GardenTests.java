package shrinkbeyond.dev;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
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
	private static final int TIMEOUT = 300;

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
}
