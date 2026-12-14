package shrinkbeyond.dev;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.cow.MushroomCow;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.SuspiciousStewEffects;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarvedPumpkinBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.mixin.MushroomCowAccessor;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** What tiny players do with the things in their hands, besides digging and building. */
@GameTestNamespace(ShrinkBeyond.ID)
public class HandToolTests {
	private static final String EMPTY = Testing.EMPTY;
	/** The air above the floor. */
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	private static final BlockPos FLOOR = BLOCK.below();
	private static final int TIMEOUT = 1200;

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			helper.setBlock(new BlockPos(x, 1, 2), Blocks.STONE);
		}
	}

	/** Sets one little block in the air above the floor. */
	private static void build(GameTestHelper helper, int x, int y, int z, BlockState state) {
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		BlockPos origin = helper.absolutePos(BLOCK);
		pixels.set(new BlockPos(origin.getX() * 16 + x, origin.getY() * 16 + y, origin.getZ() * 16 + z), Pixel.built(state));
		pixels.updateNeighbours();
		helper.assertTrue(pixels.write(), "could not build");
	}

	private static BlockState at(GameTestHelper helper, BlockPos block, int x, int y, int z) {
		return Pixels.read(helper.getLevel(), helper.absolutePos(block)).get(x, y, z);
	}

	private static void expect(GameTestHelper helper, int x, int y, int z, Block block) {
		BlockState state = at(helper, BLOCK, x, y, z);
		helper.assertTrue(state.is(block), "no " + block.getDescriptionId() + " at " + x + " " + y + " " + z + ", but " + state);
	}

	private static boolean isLit(GameTestHelper helper, int x, int y, int z) {
		BlockState state = at(helper, BLOCK, x, y, z);
		return state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT);
	}

	private static ServerPlayer builder(GameTestHelper helper, double x) {
		return Testing.tiny(helper, Testing.pixel(BLOCK, x, 0, 5.5), Items.AIR);
	}

	/** Clicks one side of the pixel at this spot of the block above the floor. */
	private static void click(GameTestHelper helper, ServerPlayer player, Direction side, int x, int y, int z) {
		Testing.rightClick(player, Testing.hit(
			helper, BLOCK, side, x + 0.5 + side.getStepX() * 0.5, y + 0.5 + side.getStepY() * 0.5, z + 0.5 + side.getStepZ() * 0.5
		));
	}

	private static void onFloor(GameTestHelper helper, ServerPlayer player, Item item, int x, int z) {
		Testing.hold(player, item, 1);
		Testing.rightClick(player, Testing.hit(helper, FLOOR, Direction.UP, x + 0.5, 16, z + 0.5));
	}

	private static boolean holds(ServerPlayer player, Item item) {
		ItemStack held = player.getMainHandItem();
		return TinyItem.isTiny(held) && TinyItem.grow(held).is(item);
	}

	/** Whether any normal sized item is lying around. */
	private static boolean droppedBig(GameTestHelper helper) {
		return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(helper.absolutePos(BLOCK)).inflate(2.0))
			.stream().anyMatch(item -> !TinyItem.isTiny(item.getItem()));
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void lightersLightAndHandsPutOut(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = builder(helper, 7.5);
		onFloor(helper, player, Items.CANDLE, 6, 8);
		onFloor(helper, player, Items.CAKE, 8, 8);
		expect(helper, 6, 0, 8, Blocks.CANDLE);
		expect(helper, 8, 0, 8, Blocks.CAKE);
		Testing.hold(player, Items.CANDLE, 2);
		click(helper, player, Direction.UP, 8, 0, 8);
		expect(helper, 8, 0, 8, Blocks.CANDLE_CAKE);
		helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "a candle for the cake");

		Testing.hold(player, Items.FLINT_AND_STEEL, 1);
		click(helper, player, Direction.UP, 6, 0, 8);
		click(helper, player, Direction.UP, 8, 0, 8);
		helper.assertTrue(isLit(helper, 6, 0, 8), "candle not lit");
		helper.assertTrue(isLit(helper, 8, 0, 8), "cake not lit");
		helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 2, "wear on the lighter");

		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		click(helper, player, Direction.UP, 6, 0, 8);
		click(helper, player, Direction.UP, 8, 0, 8);
		helper.assertFalse(isLit(helper, 6, 0, 8) || isLit(helper, 8, 0, 8), "an empty hand should put candles out");

		Testing.hold(player, Items.FIRE_CHARGE, 2);
		click(helper, player, Direction.UP, 6, 0, 8);
		helper.assertTrue(isLit(helper, 6, 0, 8), "fire charge");
		helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "one charge used");

		// A normal lighter lights the little candle too, instead of starting a big fire next to it.
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
		click(helper, player, Direction.UP, 8, 0, 8);
		helper.assertTrue(isLit(helper, 8, 0, 8), "normal lighter");
		helper.assertTrue(helper.getBlockState(BLOCK.above()).isAir(), "no big fire");

		// Digging the cake gives the candle back.
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(8, 0, 8), 1));
		helper.assertValueEqual(Testing.tinyCount(player, Items.CANDLE), 1, "candle back");

		// Campfires cannot be put down tiny here yet, but light and go out like the big ones.
		build(helper, 10, 0, 8, Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT, false));
		ServerPlayer camper = builder(helper, 10.5);
		Testing.hold(camper, Items.FLINT_AND_STEEL, 1);
		click(helper, camper, Direction.UP, 10, 0, 8);
		helper.assertTrue(isLit(helper, 10, 0, 8), "campfire");
		Testing.hold(camper, Items.IRON_SHOVEL, 1);
		click(helper, camper, Direction.UP, 10, 0, 8);
		helper.assertFalse(isLit(helper, 10, 0, 8), "shovel puts the campfire out");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleTntIsLitByHand(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = builder(helper, 7.5);
		onFloor(helper, player, Items.TNT, 6, 8);
		expect(helper, 6, 0, 8, Blocks.TNT);
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> {
				Testing.hold(player, Items.FLINT_AND_STEEL, 1);
				click(helper, player, Direction.UP, 6, 0, 8);
				helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 1, "wear on the lighter");
			})
			.thenWaitUntil(() -> helper.assertTrue(at(helper, BLOCK, 6, 0, 8).isAir(), "TNT still there"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void shovelMakesPaths(GameTestHelper helper) {
		helper.setBlock(FLOOR, Blocks.GRASS_BLOCK);
		ServerPlayer player = builder(helper, 7.5);
		Testing.hold(player, Items.IRON_SHOVEL, 1);
		Testing.rightClick(player, Testing.hit(helper, FLOOR, Direction.UP, 6.5, 16, 8.5));
		helper.assertTrue(at(helper, FLOOR, 6, 15, 8).is(Blocks.DIRT_PATH), "no path");
		helper.assertTrue(at(helper, FLOOR, 7, 15, 8).is(Blocks.GRASS_BLOCK), "only one pixel");
		helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 1, "wear on the shovel");
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(FLOOR), PixelGrid.index(6, 15, 8), 1));
		helper.assertValueEqual(Testing.tinyCount(player, Items.DIRT), 1, "a path gives dirt");
		helper.assertValueEqual(Testing.tinyCount(player, Items.DIRT_PATH), 0, "not the path");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void axeStripsAndScrapesAndHoneycombWaxes(GameTestHelper helper) {
		floor(helper);
		BlockPos log = BLOCK.east();
		helper.setBlock(log, Blocks.OAK_LOG);
		ServerPlayer player = builder(helper, 14.5);
		Testing.hold(player, Items.IRON_AXE, 1);
		Testing.rightClick(player, Testing.hit(helper, log, Direction.WEST, 0, 1.5, 8.5));
		helper.assertTrue(at(helper, log, 0, 1, 8).is(Blocks.STRIPPED_OAK_LOG), "not stripped");
		helper.assertTrue(at(helper, log, 0, 2, 8).is(Blocks.OAK_LOG), "only one pixel");

		ServerPlayer smith = builder(helper, 6.5);
		build(helper, 6, 0, 8, Blocks.COPPER_BLOCK.weathering().exposed().defaultBlockState());
		Testing.hold(smith, Items.IRON_AXE, 1);
		click(helper, smith, Direction.UP, 6, 0, 8);
		expect(helper, 6, 0, 8, Blocks.COPPER_BLOCK.weathering().unaffected());
		Testing.hold(smith, Items.HONEYCOMB, 2);
		click(helper, smith, Direction.UP, 6, 0, 8);
		expect(helper, 6, 0, 8, Blocks.COPPER_BLOCK.waxed().unaffected());
		helper.assertValueEqual(smith.getMainHandItem().getCount(), 1, "one comb used");
		Testing.hold(smith, Items.IRON_AXE, 1);
		click(helper, smith, Direction.UP, 6, 0, 8);
		expect(helper, 6, 0, 8, Blocks.COPPER_BLOCK.weathering().unaffected());

		// A normal sized axe works on normal sized things.
		build(helper, 6, 0, 8, Blocks.COPPER_BLOCK.weathering().exposed().defaultBlockState());
		smith.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
		click(helper, smith, Direction.UP, 6, 0, 8);
		expect(helper, 6, 0, 8, Blocks.COPPER_BLOCK.weathering().exposed());
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void shearsCarvePumpkins(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = builder(helper, 6.5);
		onFloor(helper, player, Items.PUMPKIN, 6, 8);
		expect(helper, 6, 0, 8, Blocks.PUMPKIN);
		Testing.hold(player, Items.SHEARS, 1);
		click(helper, player, Direction.SOUTH, 6, 0, 8);
		expect(helper, 6, 0, 8, Blocks.CARVED_PUMPKIN);
		helper.assertValueEqual(at(helper, BLOCK, 6, 0, 8).getValue(CarvedPumpkinBlock.FACING), Direction.SOUTH, "face");
		helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 1, "wear on the shears");
		helper.assertValueEqual(Testing.tinyCount(player, Items.PUMPKIN_SEEDS), 4, "seeds");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void hivesGiveTinyHoneyAndComb(GameTestHelper helper) {
		floor(helper);
		BlockState ripe = Blocks.BEEHIVE.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL, 5);
		helper.setBlock(BLOCK, ripe);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, -1, 4, 8), Items.AIR);
		Testing.hold(player, Items.GLASS_BOTTLE, 2);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.WEST, 0, 5, 8));
		helper.assertValueEqual(Testing.tinyCount(player, Items.HONEY_BOTTLE), 1, "tiny honey");
		helper.assertValueEqual(Testing.tinyCount(player, Items.GLASS_BOTTLE), 1, "one bottle filled");
		helper.assertValueEqual(helper.getBlockState(BLOCK).getValue(BeehiveBlock.HONEY_LEVEL), 0, "honey taken");

		helper.setBlock(BLOCK, ripe);
		Testing.hold(player, Items.SHEARS, 1);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.WEST, 0, 5, 8));
		helper.assertValueEqual(helper.getBlockState(BLOCK).getValue(BeehiveBlock.HONEY_LEVEL), 0, "comb taken");
		helper.assertFalse(droppedBig(helper), "nothing normal sized from tiny shears");
		helper.assertValueEqual(Testing.tinyCount(player, Items.HONEYCOMB), 3, "tiny comb");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void bottlesFillFromWater(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = builder(helper, 6.5);
		build(helper, 6, 0, 8, Blocks.WATER.defaultBlockState());
		Testing.hold(player, Items.GLASS_BOTTLE, 1);
		player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, helper.absoluteVec(Testing.pixel(BLOCK, 6.5, 0.5, 8.5)));
		Testing.rightClick(player, Testing.hit(helper, FLOOR, Direction.UP, 6.5, 16, 8.5));
		helper.assertTrue(isWaterBottle(player), "no water bottle, but " + player.getMainHandItem());
		expect(helper, 6, 0, 8, Blocks.WATER);

		// Out of big water, where there is nothing to click.
		helper.setBlock(BLOCK, Blocks.WATER);
		ServerPlayer swimmer = Testing.tiny(helper, new Vec3(2.5, 2.9, 2.5), Items.AIR);
		swimmer.setXRot(90.0F);
		Testing.hold(swimmer, Items.GLASS_BOTTLE, 1);
		swimmer.gameMode.useItem(swimmer, swimmer.level(), swimmer.getMainHandItem(), InteractionHand.MAIN_HAND);
		helper.assertTrue(isWaterBottle(swimmer), "no water bottle from big water, but " + swimmer.getMainHandItem());
		helper.succeed();
	}

	private static boolean isWaterBottle(ServerPlayer player) {
		return holds(player, Items.POTION) && player.getMainHandItem().get(DataComponents.POTION_CONTENTS).is(Potions.WATER);
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void shearsSnipSheep(GameTestHelper helper) {
		floor(helper);
		Sheep sheep = helper.spawnWithNoFreeWill(EntityTypes.SHEEP, BLOCK);
		sheep.setColor(DyeColor.RED);
		ServerPlayer player = builder(helper, 8.5);
		Testing.hold(player, Items.SHEARS, 1);
		player.interactOn(sheep, InteractionHand.MAIN_HAND, Vec3.ZERO);
		int first = Testing.tinyCount(player, Items.WOOL.pick(DyeColor.RED));
		helper.assertTrue(first >= 1 && first <= 3, "a few bits of wool, not " + first);
		helper.assertFalse(sheep.isSheared(), "one snip should leave the fleece");
		helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 1, "wear on the shears");
		helper.assertFalse(droppedBig(helper), "no normal wool");

		ServerPlayer big = Testing.survivor(helper, new Vec3(2.5, 2.0, 3.5), Items.AIR);
		Testing.hold(big, Items.SHEARS, 1);
		big.interactOn(sheep, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertValueEqual(big.getMainHandItem().getDamageValue(), 0, "tiny shears do nothing in big hands");

		for (int snip = 1; snip < 64; snip++) {
			player.interactOn(sheep, InteractionHand.MAIN_HAND, Vec3.ZERO);
		}
		helper.assertTrue(sheep.isSheared(), "the fleece runs out");
		player.interactOn(sheep, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 64, "nothing left to snip");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void bucketsAndBowlsMilk(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = builder(helper, 8.5);
		Cow cow = helper.spawnWithNoFreeWill(EntityTypes.COW, BLOCK);
		Goat goat = helper.spawnWithNoFreeWill(EntityTypes.GOAT, BLOCK);
		for (net.minecraft.world.entity.Entity animal : new net.minecraft.world.entity.Entity[] {cow, goat}) {
			Testing.hold(player, Items.BUCKET, 1);
			player.interactOn(animal, InteractionHand.MAIN_HAND, Vec3.ZERO);
			helper.assertTrue(holds(player, Items.MILK_BUCKET), "no tiny milk from " + animal + ", but " + player.getMainHandItem());
		}
		cow.setBaby(true);
		Testing.hold(player, Items.BUCKET, 1);
		player.interactOn(cow, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(holds(player, Items.BUCKET), "calves give no milk");

		MushroomCow mooshroom = helper.spawnWithNoFreeWill(EntityTypes.MOOSHROOM, BLOCK);
		Testing.hold(player, Items.BOWL, 1);
		player.interactOn(mooshroom, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(holds(player, Items.MUSHROOM_STEW), "no tiny stew, but " + player.getMainHandItem());

		((MushroomCowAccessor) mooshroom).shrinkbeyond$setStewEffects(new SuspiciousStewEffects(
			java.util.List.of(new SuspiciousStewEffects.Entry(MobEffects.NIGHT_VISION, 100))
		));
		Testing.hold(player, Items.BOWL, 1);
		player.interactOn(mooshroom, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(holds(player, Items.SUSPICIOUS_STEW), "no tiny suspicious stew, but " + player.getMainHandItem());
		helper.assertTrue(player.getMainHandItem().has(DataComponents.SUSPICIOUS_STEW_EFFECTS), "with its effect");

		TinySize.setScale(player, 1.0);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOWL));
		player.interactOn(mooshroom, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(player.getMainHandItem().is(Items.MUSHROOM_STEW), "normal bowls still work");
		helper.succeed();
	}

	/** How many pieces came out, and how many of the pixels that were dug were of the material asked about. */
	private record Dug(int pieces, int pixels) {
	}

	/** Digs an eighth of a block with a diamond pickaxe. Ore is only flecks in stone. */
	private static Dug dug(GameTestHelper helper, Block block, Item piece, int fortune) {
		helper.setBlock(BLOCK, block);
		int pixels = 0;
		for (int x = 0; x < 8; x++) {
			for (int y = 8; y < 16; y++) {
				for (int z = 0; z < 8; z++) {
					pixels += at(helper, BLOCK, x, y, z).is(block) ? 1 : 0;
				}
			}
		}
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, -1, 12, 4), Items.AIR);
		ItemStack pickaxe = new ItemStack(Items.DIAMOND_PICKAXE);
		if (fortune > 0) {
			pickaxe.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FORTUNE), fortune);
		}
		player.setItemInHand(InteractionHand.MAIN_HAND, TinyItem.shrink(pickaxe));
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(0, 8, 0), 8));
		int pieces = Testing.tinyCount(player, piece);
		helper.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(3.0)).forEach(ItemEntity::discard);
		return new Dug(pieces, pixels);
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void fortuneGivesMorePieces(GameTestHelper helper) {
		for (Block ore : new Block[] {Blocks.DIAMOND_ORE, Blocks.COPPER_ORE}) {
			Item piece = ore == Blocks.DIAMOND_ORE ? Items.DIAMOND : Items.RAW_COPPER;
			Dug plain = dug(helper, ore, piece, 0);
			helper.assertTrue(plain.pixels() >= 20, "too few flecks to judge by: " + plain.pixels());
			helper.assertValueEqual(plain.pieces(), plain.pixels(), "a piece a fleck of " + ore);
			// 2.2 times as much on average, never less than one and at most four.
			Dug lucky = dug(helper, ore, piece, 3);
			helper.assertTrue(
				lucky.pieces() > lucky.pixels() * 1.3 && lucky.pieces() <= lucky.pixels() * 4,
				"Fortune III gave " + lucky.pieces() + " from " + lucky.pixels() + " flecks of " + ore
			);
		}
		Dug stone = dug(helper, Blocks.STONE, Items.COBBLESTONE, 3);
		helper.assertValueEqual(stone.pieces(), 512, "no more stone with Fortune");
		Dug diamond = dug(helper, Blocks.DIAMOND_BLOCK, Items.DIAMOND, 3);
		helper.assertValueEqual(diamond.pieces(), 512, "nor out of a block of diamond");
		helper.succeed();
	}
}
