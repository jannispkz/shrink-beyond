package shrinkbeyond.dev;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.TinyItem;

/** Little flames and little lava. */
@GameTestHolder(ShrinkBeyond.ID)
public class FireTests {
	private static final String EMPTY = Testing.EMPTY;
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	/** Fire takes its time, and the chances are what they are in the game. */
	private static final int TIMEOUT = 3000;
	/** The test world keeps fire still, so these run on their own with it let loose. */
	private static final String BATCH = "littlefire";
	/** The game puts the mod's name before the batch of a test, but not before that of these. */
	private static final String SET_UP = ShrinkBeyond.ID + "." + BATCH;

	@BeforeBatch(batch = SET_UP)
	public static void letFireSpread(ServerLevel level) {
		level.getGameRules().getRule(GameRules.RULE_DOFIRETICK).set(true, level.getServer());
	}

	@AfterBatch(batch = SET_UP)
	public static void keepFireStill(ServerLevel level) {
		level.getGameRules().getRule(GameRules.RULE_DOFIRETICK).set(false, level.getServer());
	}

	@BeforeBatch(batch = ShrinkBeyond.ID + ".littlerain")
	public static void rain(ServerLevel level) {
		letFireSpread(level);
		level.setWeatherParameters(0, 100000, true, false);
		level.setRainLevel(1.0F);
	}

	@AfterBatch(batch = ShrinkBeyond.ID + ".littlerain")
	public static void clearUp(ServerLevel level) {
		keepFireStill(level);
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
		BlockPos origin = helper.absolutePos(block);
		return new BlockPos(origin.getX() * 16, origin.getY() * 16, origin.getZ() * 16);
	}

	private static void set(GameTestHelper helper, int x, int y, int z, BlockState state) {
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		pixels.set(first(helper, BLOCK).offset(x, y, z), state.isAir() ? Pixel.AIR : Pixel.built(state));
		pixels.updateNeighbours();
		helper.assertTrue(pixels.write(), "could not build");
	}

	private static BlockState at(GameTestHelper helper, BlockPos block, int x, int y, int z) {
		PixelGrid grid = Pixels.read(helper.getLevel(), helper.absolutePos(block));
		return grid == null ? Blocks.BEDROCK.defaultBlockState() : grid.get(x, y, z);
	}

	private static BlockState at(GameTestHelper helper, int x, int y, int z) {
		return at(helper, BLOCK, x, y, z);
	}

	/** A tiny player beside the block that is worked on. */
	private static ServerPlayer worker(GameTestHelper helper) {
		return Testing.tiny(helper, Testing.pixel(BLOCK, 8.5, 0.0, 12.5), Items.AIR);
	}

	/** Clicks the top of the floor, at a pixel of the block above it. */
	private static void clickFloor(GameTestHelper helper, ServerPlayer player, int x, int z) {
		Testing.rightClick(player, Testing.hit(helper, BLOCK.below(), Direction.UP, x + 0.5, 16.0, z + 0.5));
	}

	/** Clicks the top of a little thing. */
	private static void clickTop(GameTestHelper helper, ServerPlayer player, int x, int y, int z) {
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, x + 0.5, y + 1.0, z + 0.5));
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = BATCH)
	public void flintAndSteelStrikesAFlameThatGoesOut(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = worker(helper);
		Testing.hold(player, Items.FLINT_AND_STEEL, 1);
		clickFloor(helper, player, 8, 8);
		helper.assertTrue(at(helper, 8, 0, 8).is(Blocks.FIRE), "no flame: " + at(helper, 8, 0, 8));
		helper.assertTrue(player.getMainHandItem().getDamageValue() == 1, "the flint and steel was not worn");
		// On plain stone it dies by itself.
		helper.startSequence().thenWaitUntil(() -> helper.assertTrue(at(helper, 8, 0, 8).isAir() || at(helper, 8, 0, 8).is(Blocks.BEDROCK), "still burning"))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = BATCH)
	public void fireChargeIsUsedUp(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = worker(helper);
		Testing.hold(player, Items.FIRE_CHARGE, 3);
		clickFloor(helper, player, 8, 8);
		helper.assertTrue(at(helper, 8, 0, 8).is(Blocks.FIRE), "no flame");
		helper.assertTrue(player.getMainHandItem().getCount() == 2, "charges: " + player.getMainHandItem().getCount());
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = BATCH)
	public void littleFireBurnsLittleWool(GameTestHelper helper) {
		floor(helper);
		for (int x = 6; x < 11; x++) {
			for (int z = 6; z < 11; z++) {
				set(helper, x, 0, z, Blocks.WHITE_WOOL.defaultBlockState());
			}
		}
		set(helper, 2, 0, 2, Blocks.STONE.defaultBlockState());
		ServerPlayer player = worker(helper);
		Testing.hold(player, Items.FLINT_AND_STEEL, 1);
		// One flame may burn what is under it and die, as in the game. A few of them take more than that.
		for (int corner = 0; corner < 4; corner++) {
			clickTop(helper, player, corner < 2 ? 7 : 9, 0, corner % 2 == 0 ? 7 : 9);
		}
		helper.assertTrue(at(helper, 9, 1, 9).is(Blocks.FIRE), "no flame on the wool");
		helper.startSequence().thenWaitUntil(() -> {
			int burned = 0;
			for (int x = 6; x < 11; x++) {
				for (int z = 6; z < 11; z++) {
					burned += at(helper, x, 0, z).is(Blocks.WHITE_WOOL) ? 0 : 1;
				}
			}
			helper.assertTrue(burned >= 3, "burned: " + burned);
		}).thenExecute(() -> helper.assertTrue(at(helper, 2, 0, 2).is(Blocks.STONE), "stone burned")).thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = BATCH)
	public void burntPiecesOfBigWoolLeaveNothing(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.WHITE_WOOL);
		BlockPos above = BLOCK.above();
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(above, 8.5, 0.0, 12.5), Items.AIR);
		// Dug once, so that the block is made of pixels.
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		pixels.set(first(helper, BLOCK).offset(2, 15, 2), Pixel.AIR);
		pixels.updateNeighbours();
		helper.assertTrue(pixels.write(), "could not dig");
		Testing.hold(player, Items.FLINT_AND_STEEL, 1);
		for (int x = 5; x < 12; x++) {
			Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, x + 0.5, 16.0, 8.5));
		}
		helper.assertTrue(at(helper, above, 8, 0, 8).is(Blocks.FIRE), "no flame: " + at(helper, above, 8, 0, 8));
		helper.startSequence().thenWaitUntil(() -> {
			PixelGrid grid = Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK));
			helper.assertTrue(grid != null && grid.count() <= PixelGrid.VOLUME - 5, "not much burned: " + (grid == null ? -1 : grid.count()));
		}).thenExecute(() -> {
			AABB around = new AABB(helper.absolutePos(BLOCK)).inflate(2.0);
			helper.assertTrue(helper.getLevel().getEntitiesOfClass(ItemEntity.class, around).isEmpty(), "burnt wool dropped pieces");
		}).thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = BATCH)
	public void littleFireLightsLittleTnt(GameTestHelper helper) {
		floor(helper);
		// On netherrack the flame stays until it gets to the TNT beside it.
		set(helper, 8, 0, 8, Blocks.NETHERRACK.defaultBlockState());
		set(helper, 9, 0, 8, Blocks.STONE.defaultBlockState());
		set(helper, 9, 1, 8, Blocks.TNT.defaultBlockState());
		ServerPlayer player = worker(helper);
		Testing.hold(player, Items.FLINT_AND_STEEL, 1);
		clickTop(helper, player, 8, 0, 8);
		helper.startSequence().thenWaitUntil(() -> helper.assertTrue(!at(helper, 9, 1, 8).is(Blocks.TNT), "the TNT was not lit")).thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = BATCH)
	public void waterPutsALittleFlameOut(GameTestHelper helper) {
		floor(helper);
		set(helper, 8, 0, 8, Blocks.NETHERRACK.defaultBlockState());
		ServerPlayer player = worker(helper);
		Testing.hold(player, Items.FLINT_AND_STEEL, 1);
		clickTop(helper, player, 8, 0, 8);
		helper.assertTrue(at(helper, 8, 1, 8).is(Blocks.FIRE), "no flame");
		Testing.hold(player, Items.WATER_BUCKET, 1);
		clickTop(helper, player, 8, 0, 8);
		helper.assertTrue(at(helper, 8, 1, 8).is(Blocks.WATER), "not put out: " + at(helper, 8, 1, 8));
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = BATCH)
	public void aBlockGoesWhereAFlameWas(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = worker(helper);
		Testing.hold(player, Items.FLINT_AND_STEEL, 1);
		clickFloor(helper, player, 8, 8);
		Testing.hold(player, Items.STONE, 1);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 8.5, 0.5, 8.5));
		helper.assertTrue(at(helper, 8, 0, 8).is(Blocks.STONE), "not replaced: " + at(helper, 8, 0, 8));
		helper.succeed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = BATCH)
	public void littleFireBurnsTinyPlayersAndThings(GameTestHelper helper) {
		floor(helper);
		set(helper, 8, 0, 8, Blocks.NETHERRACK.defaultBlockState());
		set(helper, 8, 1, 8, Blocks.FIRE.defaultBlockState());
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8.5, 1.0, 8.5), Items.AIR);
		Vec3 there = helper.absoluteVec(Testing.pixel(BLOCK, 8.5, 1.0, 8.5));
		ItemEntity item = new ItemEntity(helper.getLevel(), there.x, there.y, there.z, TinyItem.shrink(new ItemStack(Items.STICK)), 0, 0, 0);
		helper.getLevel().addFreshEntity(item);
		// Nobody can be hurt in their first moments, which only the full tick counts down.
		for (int i = 0; i < 100; i++) {
			player.setPos(there);
			player.tick();
			player.doTick();
		}
		helper.assertTrue(player.getHealth() < player.getMaxHealth(), "the flame did not hurt");
		helper.assertTrue(player.getRemainingFireTicks() > 0, "not on fire: " + player.getRemainingFireTicks());
		helper.startSequence().thenWaitUntil(() -> helper.assertTrue(!item.isAlive(), "the stick did not burn up")).thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = "littlerain", skyAccess = true)
	public void rainPutsLittleFlamesOut(GameTestHelper helper) {
		floor(helper);
		for (int x = 4; x < 12; x++) {
			set(helper, x, 0, 8, Blocks.OAK_PLANKS.defaultBlockState());
			set(helper, x, 1, 8, Blocks.FIRE.defaultBlockState());
		}
		// On planks they would burn for a long time.
		helper.startSequence().thenWaitUntil(() -> {
			PixelGrid grid = Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK));
			helper.assertTrue(grid != null && !grid.hasFire(), "still burning in the rain");
		}).thenSucceed();
	}
}
