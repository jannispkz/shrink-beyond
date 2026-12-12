package shrinkbeyond.dev;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.interact.Holes;
import shrinkbeyond.pixel.LittleAmbience;
import shrinkbeyond.pixel.LittleRain;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;

/** Rain, flames, choking sand, cauldron water and weathering copper, for the little world. */
@GameTestHolder(ShrinkBeyond.ID)
public class LittleWorldTests {
	private static final String EMPTY = Testing.EMPTY;
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	private static final BlockPos FLOOR = BLOCK.below();
	private static final int TIMEOUT = 1200;
	private static final String RAIN = "worldrain";

	@BeforeBatch(batch = ShrinkBeyond.ID + "." + RAIN)
	public static void rain(ServerLevel level) {
		level.setWeatherParameters(0, 100000, true, false);
		level.setRainLevel(1.0F);
	}

	@AfterBatch(batch = ShrinkBeyond.ID + "." + RAIN)
	public static void clearUp(ServerLevel level) {
		level.setWeatherParameters(100000, 0, false, false);
		level.setRainLevel(0.0F);
	}

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static BlockPos first(GameTestHelper helper, BlockPos block) {
		return new PixelRegion(helper.absolutePos(block), 0, 1).first();
	}

	private static void set(GameTestHelper helper, int x, int y, int z, BlockState state) {
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		pixels.set(first(helper, BLOCK).offset(x, y, z), Pixel.built(state));
		pixels.updateNeighbours();
		helper.assertTrue(pixels.write(), "could not build");
	}

	private static BlockState at(GameTestHelper helper, int x, int y, int z) {
		return Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).get(x, y, z);
	}

	private static void dig(GameTestHelper helper, ServerPlayer player, int x, int y, int z) {
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(x, y, z), 1));
	}

	/** Clicks the floor from close by, as a tiny arm is short. */
	private static void clickFloor(GameTestHelper helper, ServerPlayer player, int x, int z) {
		Testing.move(helper, player, Testing.pixel(BLOCK, x + 0.5, 0.0, z + 3.5));
		Testing.rightClick(player, Testing.hit(helper, FLOOR, Direction.UP, x + 0.5, 16.0, z + 0.5));
	}

	private static void randomTicks(GameTestHelper helper, BlockPos block, int times) {
		ServerLevel level = helper.getLevel();
		BlockPos pos = helper.absolutePos(block);
		for (int i = 0; i < times; i++) {
			level.getBlockState(pos).randomTick(level, pos, level.random);
		}
	}

	// Rain

	/** A tiny player at the bottom of a pit dug into the top of a block of stone. */
	private static ServerPlayer inPit(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.STONE);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8.5, 16.0, 8.5), Items.IRON_PICKAXE);
		for (int y = 15; y >= 13; y--) {
			dig(helper, player, 8, y, 8);
		}
		Testing.move(helper, player, Testing.pixel(BLOCK, 8.5, 13.0, 8.5));
		return player;
	}

	private static ItemStack riptide(GameTestHelper helper) {
		ItemStack trident = new ItemStack(Items.TRIDENT);
		trident.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.RIPTIDE), 1);
		return TinyItem.shrink(trident);
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = RAIN, skyAccess = true)
	public static void rainReachesDownIntoADugBlock(GameTestHelper helper) {
		ServerPlayer player = inPit(helper);
		double bottom = helper.absolutePos(BLOCK).getY() + 13.0 / 16;
		double floor = LittleRain.floor(helper.getLevel(), player.getX(), player.getZ());
		helper.assertTrue(Math.abs(floor - bottom) < 1.0E-6, "the rain stops at " + floor + ", the pit is at " + bottom);
		helper.assertTrue(player.isInWaterOrRain(), "dry at the bottom of the pit");
		player.setRemainingFireTicks(200);
		player.doTick();
		helper.assertTrue(player.getRemainingFireTicks() <= 0, "still burning: " + player.getRemainingFireTicks());
		player.setItemInHand(InteractionHand.MAIN_HAND, riptide(helper));
		player.gameMode.useItem(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
		helper.assertTrue(player.isUsingItem(), "riptide cannot be raised in the rain");
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = RAIN, skyAccess = true)
	public static void aLittleRoofKeepsTheRainOff(GameTestHelper helper) {
		ServerPlayer player = inPit(helper);
		set(helper, 8, 15, 8, Blocks.OAK_PLANKS.defaultBlockState());
		helper.assertFalse(player.isInWaterOrRain(), "wet under a roof");
		player.setItemInHand(InteractionHand.MAIN_HAND, riptide(helper));
		player.gameMode.useItem(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
		helper.assertFalse(player.isUsingItem(), "riptide without rain");
		helper.succeed();
	}

	// Flames

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleFlamesShowInTheirOwnPixel(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8.5, 0.0, 13.5), Items.AIR);
		Testing.hold(player, Items.TORCH, 1);
		clickFloor(helper, player, 2, 8);
		Testing.hold(player, Items.CAMPFIRE, 1);
		clickFloor(helper, player, 6, 8);
		set(helper, 10, 0, 8, Blocks.STONE.defaultBlockState());
		BlockPos pos = helper.absolutePos(BLOCK);
		PixelGrid grid = Pixels.read(helper.getLevel(), pos);
		helper.assertTrue(grid.get(6, 0, 8).getValue(CampfireBlock.LIT), "no lit campfire");
		helper.assertValueEqual(LittleAmbience.flames(grid).size(), 2, "pixels with flames");
		Vec3[] placed = new Vec3[1];
		Vec3 made = Vec3.atLowerCornerOf(pos).add(0.5, 0.7, 0.5);
		LittleAmbience.inPixel(pos, first(helper, BLOCK), PixelGrid.index(2, 0, 8), () -> placed[0] = LittleAmbience.place(made));
		Vec3 wanted = Vec3.atLowerCornerOf(pos).add(2.5 / 16, 0.7 / 16, 8.5 / 16);
		helper.assertTrue(placed[0].distanceTo(wanted) < 1.0E-6, "the flame is at " + placed[0] + " and not " + wanted);
		helper.assertFalse(LittleAmbience.isLittle(), "everything after is still little");
		// What the client runs does not trip over anything here.
		helper.getLevel().getBlockState(pos).getBlock().animateTick(helper.getLevel().getBlockState(pos), helper.getLevel(), pos, helper.getLevel().random);
		helper.succeed();
	}

	// Choking

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleSandOnTheHeadChokes(GameTestHelper helper) {
		floor(helper);
		for (int y = 0; y < 9; y++) {
			set(helper, 5, y, 8, Blocks.STONE.defaultBlockState());
		}
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 4.5, 0.0, 8.5), Items.AIR);
		// Newly joined players cannot be hurt for a moment.
		for (int i = 0; i < 61; i++) {
			player.tick();
		}
		Testing.hold(player, Items.SAND, 2);
		Runnable place = () -> Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.WEST, 5.0, 7.5, 8.5));
		helper.assertFalse(player.isInWall(), "choking with nothing there");
		place.run();
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 4, 0, 8).is(Blocks.SAND), "the sand has not landed"))
			.thenExecute(place)
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 4, 1, 8).is(Blocks.SAND), "no sand around the head"))
			.thenExecute(() -> {
				helper.assertTrue(player.isInWall(), "not choking in sand");
				float health = player.getHealth();
				player.doTick();
				helper.assertTrue(player.getHealth() < health, "not hurt by the sand");
			})
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void gravelChokesButATorchDoesNot(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 4.5, 0.0, 8.5), Items.AIR);
		set(helper, 4, 1, 8, Blocks.TORCH.defaultBlockState());
		helper.assertFalse(player.isInWall(), "choking on a torch");
		set(helper, 4, 1, 8, Blocks.GRAVEL.defaultBlockState());
		helper.assertTrue(player.isInWall(), "not choking in gravel");
		helper.succeed();
	}

	// Cauldrons

	private static void fillCauldron(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.CAULDRON);
		ServerPlayer big = Testing.survivor(helper, new Vec3(2.5, 2.0, 4.5), Items.WATER_BUCKET);
		Testing.rightClick(big, Testing.hit(helper, BLOCK, Direction.UP, 8.0, 16.0, 8.0));
		helper.assertBlockState(BLOCK, state -> state.is(Blocks.WATER_CAULDRON), () -> "the cauldron was not filled");
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void aCauldronIsWaterForTheTiny(GameTestHelper helper) {
		fillCauldron(helper);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8.0, 4.0, 8.0), Items.AIR);
		// The game only knows a tick later that the head went under.
		player.doTick();
		player.doTick();
		helper.assertTrue(player.isInWater(), "not in the water");
		helper.assertTrue(player.isUnderWater(), "head not under water");
		int air = player.getAirSupply();
		double start = player.getY();
		player.setJumping(true);
		for (int i = 0; i < 20; i++) {
			player.doTick();
		}
		helper.assertTrue(player.getY() > start + 2.0 / 16, "cannot swim up: " + (player.getY() - start) * 16 + " pixels");
		player.setJumping(false);
		Testing.move(helper, player, Testing.pixel(BLOCK, 8.0, 4.0, 8.0));
		for (int i = 0; i < 5; i++) {
			player.doTick();
		}
		helper.assertTrue(player.getAirSupply() < air, "not running out of air");
		helper.setBlock(BLOCK, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 1));
		Testing.move(helper, player, Testing.pixel(BLOCK, 8.0, 10.0, 8.0));
		player.setDeltaMovement(Vec3.ZERO);
		player.doTick();
		player.doTick();
		helper.assertFalse(player.isUnderWater(), "under water above what is in a low cauldron");
		helper.succeed();
	}

	// Something tiny comes up as slowly for its size as something big does in deep water.
	@GameTest(template = EMPTY, timeoutTicks = 900)
	public static void tinyThingsFloatInACauldron(GameTestHelper helper) {
		fillCauldron(helper);
		Vec3 at = helper.absoluteVec(Testing.pixel(BLOCK, 8.0, 5.0, 8.0));
		ItemEntity item = new ItemEntity(helper.getLevel(), at.x, at.y, at.z, TinyItem.shrink(new ItemStack(Items.STICK)), 0.0, 0.0, 0.0);
		helper.getLevel().addFreshEntity(item);
		double surface = helper.absolutePos(BLOCK).getY() + 15.0 / 16;
		helper.succeedWhen(() -> helper.assertTrue(item.getY() > surface - 1.5 / 16, "the stick is " + (surface - item.getY()) * 16 + " pixels down"));
	}

	// Copper

	private static boolean hasWeathered(BlockState state) {
		return state.getBlock() instanceof WeatheringCopper copper && copper.getAge() != WeatheringCopper.WeatherState.UNAFFECTED;
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void littleCopperWeathersAndWaxedStays(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8.5, 0.0, 13.5), Items.AIR);
		Testing.hold(player, Items.COPPER_BLOCK, 1);
		clickFloor(helper, player, 1, 8);
		Testing.hold(player, Items.WAXED_COPPER_BLOCK, 1);
		clickFloor(helper, player, 8, 8);
		Testing.hold(player, Items.COPPER_DOOR, 1);
		clickFloor(helper, player, 15, 8);
		helper.assertTrue(at(helper, 1, 0, 8).is(Blocks.COPPER_BLOCK), "no little copper: " + at(helper, 1, 0, 8));
		helper.assertTrue(at(helper, 15, 1, 8).is(Blocks.COPPER_DOOR), "no little door: " + at(helper, 15, 1, 8));
		randomTicks(helper, BLOCK, 1000);
		helper.assertTrue(hasWeathered(at(helper, 1, 0, 8)), "the copper did not weather: " + at(helper, 1, 0, 8));
		helper.assertTrue(at(helper, 8, 0, 8).is(Blocks.WAXED_COPPER_BLOCK), "waxed copper changed: " + at(helper, 8, 0, 8));
		helper.assertTrue(hasWeathered(at(helper, 15, 0, 8)), "the door did not weather: " + at(helper, 15, 0, 8));
		helper.assertTrue(at(helper, 15, 1, 8).is(at(helper, 15, 0, 8).getBlock()), "the halves differ: " + at(helper, 15, 1, 8));
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void dugCopperWeathersAsOne(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.CUT_COPPER);
		helper.setBlock(BLOCK.east(2), Blocks.WAXED_CUT_COPPER);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8.5, 16.0, 8.5), Items.IRON_PICKAXE);
		dig(helper, player, 8, 15, 8);
		Testing.move(helper, player, Testing.pixel(BLOCK.east(2), 8.5, 16.0, 8.5));
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK.east(2)), PixelGrid.index(8, 15, 8), 1));
		randomTicks(helper, BLOCK, 1000);
		randomTicks(helper, BLOCK.east(2), 1000);
		BlockState corner = at(helper, 0, 0, 0);
		helper.assertTrue(hasWeathered(corner), "dug copper did not weather: " + corner);
		helper.assertTrue(at(helper, 15, 15, 15) == corner, "it weathered in patches");
		helper.assertTrue(at(helper, 8, 15, 8).isAir(), "the hole filled up");
		BlockState waxed = Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK.east(2))).get(0, 0, 0);
		helper.assertTrue(waxed.is(Blocks.WAXED_CUT_COPPER), "dug waxed copper changed: " + waxed);
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT)
	public static void holesInACopperTrapdoorStayAsItWeathers(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.COPPER_TRAPDOOR);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 1.5, 3.0, 1.5), Items.IRON_PICKAXE);
		// A corner of the frame, which is there. The middle has windows.
		dig(helper, player, 1, 2, 1);
		BlockPos pos = helper.absolutePos(BLOCK);
		helper.assertTrue(Holes.at(helper.getLevel(), pos, helper.getLevel().getBlockState(pos)) != null, "no hole");
		randomTicks(helper, BLOCK, 1000);
		BlockState now = helper.getLevel().getBlockState(pos);
		helper.assertTrue(hasWeathered(now), "the trapdoor did not weather: " + now);
		helper.assertTrue(Holes.at(helper.getLevel(), pos, now) != null, "the hole closed up");
		helper.succeed();
	}
}
