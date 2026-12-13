package shrinkbeyond.dev;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.little.LittleTnt;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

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
	public void burningTntCannotBeTakenBack(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = worker(helper);
		Testing.hold(player, Items.TNT, 1);
		clickFloor(helper, player, 8, 8);
		helper.assertTrue(at(helper, 8, 0, 8).is(Blocks.TNT), "no TNT");
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> {
				Testing.hold(player, Items.FLINT_AND_STEEL, 1);
				clickTop(helper, player, 8, 0, 8);
				helper.assertTrue(at(helper, 8, 0, 8).isAir(), "still there");
				PixelActions.undo(player);
				PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(8, 0, 8), 1));
				helper.assertValueEqual(Testing.tinyCount(player, Items.TNT), 0, "TNT while it burns");
			})
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = BATCH)
	public void littleTntIsSeenUntilItGoesOff(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = worker(helper);
		Testing.hold(player, Items.TNT, 1);
		clickFloor(helper, player, 8, 8);
		AABB around = new AABB(helper.absolutePos(BLOCK)).inflate(1.0);
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> {
				Testing.hold(player, Items.FLINT_AND_STEEL, 1);
				clickTop(helper, player, 8, 0, 8);
				helper.assertValueEqual(helper.getLevel().getEntitiesOfClass(LittleTnt.class, around).size(), 1, "burning blocks to be seen at once");
			})
			.thenWaitUntil(() -> {
				List<LittleTnt> seen = helper.getLevel().getEntitiesOfClass(LittleTnt.class, around);
				helper.assertValueEqual(seen.size(), 1, "burning blocks to be seen");
				LittleTnt tnt = seen.getFirst();
				helper.assertTrue(tnt.getFuse() > 0 && tnt.getFuse() < 60, "fuse " + tnt.getFuse());
				Vec3 at = helper.absoluteVec(Testing.pixel(BLOCK, 8.5, 0.0, 8.5));
				helper.assertTrue(tnt.position().distanceTo(at) < 0.05, "burns at " + tnt.position() + ", not at " + at);
				helper.assertTrue(tnt.shouldRenderAtSqrDistance(30.0 * 30.0), "not seen");
			})
			.thenWaitUntil(() -> helper.assertTrue(helper.getLevel().getEntitiesOfClass(LittleTnt.class, around).isEmpty(), "still there"))
			.thenSucceed();
	}

	/** Redstone lights it at once too, and then it is no longer there to take. */
	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = BATCH)
	public void tntLitByALeverOrPlateCannotBeTakenBack(GameTestHelper helper) {
		floor(helper);
		set(helper, 5, 0, 8, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR));
		set(helper, 11, 0, 8, Blocks.STONE_PRESSURE_PLATE.defaultBlockState());
		ServerPlayer player = worker(helper);
		ServerPlayer friend = worker(helper);
		for (int x : new int[] {4, 12}) {
			Testing.hold(player, Items.TNT, 1);
			clickFloor(helper, player, x, 8);
			helper.assertTrue(at(helper, x, 0, 8).is(Blocks.TNT), "no TNT at " + x);
		}
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				ArmorStand stand = new ArmorStand(EntityType.ARMOR_STAND, helper.getLevel());
				stand.getAttribute(Attributes.SCALE).setBaseValue(TinySize.TINY_SCALE);
				stand.refreshDimensions();
				stand.setPos(helper.absoluteVec(Testing.pixel(BLOCK, 11.5, 0.0, 8.5)));
				helper.getLevel().addFreshEntity(stand);
				Circuits.touch(helper.getLevel(), helper.absolutePos(BLOCK), stand);
				helper.assertTrue(at(helper, 12, 0, 8).isAir(), "the plate lit nothing");
				PixelActions.undo(player);
				helper.assertValueEqual(Testing.tinyCount(player, Items.TNT), 0, "TNT by the plate while it burns");

				clickTop(helper, friend, 5, 0, 8);
				helper.assertTrue(at(helper, 4, 0, 8).isAir(), "the lever lit nothing");
				PixelActions.undo(player);
				PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(4, 0, 8), 1));
				helper.assertValueEqual(Testing.tinyCount(player, Items.TNT), 0, "TNT by the lever while it burns");
			})
			.thenSucceed();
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

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = "littlerain", skyAccess = true)
	public void rainLeavesFlamesOnNetherrack(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK.below(), Blocks.AIR);
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		// One across the border between two blocks, and one within.
		pixels.set(first(helper, BLOCK).offset(4, -1, 8), Pixel.built(Blocks.NETHERRACK.defaultBlockState()));
		pixels.set(first(helper, BLOCK).offset(4, 0, 8), Pixel.built(Blocks.FIRE.defaultBlockState()));
		pixels.set(first(helper, BLOCK).offset(12, 0, 8), Pixel.built(Blocks.NETHERRACK.defaultBlockState()));
		pixels.set(first(helper, BLOCK).offset(12, 1, 8), Pixel.built(Blocks.FIRE.defaultBlockState()));
		helper.assertTrue(pixels.write(), "could not build");
		helper.startSequence()
			.thenIdle(1000)
			.thenExecute(() -> {
				helper.assertTrue(at(helper, 12, 1, 8).is(Blocks.FIRE), "put out within a block");
				helper.assertTrue(at(helper, 4, 0, 8).is(Blocks.FIRE), "put out across a border");
			})
			.thenSucceed();
	}

	private static ServerPlayer pourer(GameTestHelper helper, Item bucket) {
		ServerPlayer player = worker(helper);
		Testing.hold(player, bucket, 1);
		return player;
	}

	/** Walls of little stone along a short channel, so that what is poured can only run along it. */
	private static void channel(GameTestHelper helper, int from, int to) {
		for (int x = from - 1; x <= to + 1; x++) {
			set(helper, x, 0, 7, Blocks.STONE.defaultBlockState());
			set(helper, x, 0, 9, Blocks.STONE.defaultBlockState());
		}
		set(helper, from - 1, 0, 8, Blocks.STONE.defaultBlockState());
		set(helper, to + 1, 0, 8, Blocks.STONE.defaultBlockState());
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = BATCH)
	public void lavaIsPouredRunsAndIsScoopedUp(GameTestHelper helper) {
		floor(helper);
		channel(helper, 6, 10);
		ServerPlayer player = pourer(helper, Items.LAVA_BUCKET);
		clickFloor(helper, player, 6, 8);
		helper.assertTrue(at(helper, 6, 0, 8).is(Blocks.LAVA), "not poured: " + at(helper, 6, 0, 8));
		helper.assertTrue(TinyItem.grow(player.getMainHandItem()).is(Items.BUCKET), "no empty bucket back");
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 7, 0, 8).is(Blocks.LAVA) && at(helper, 8, 0, 8).is(Blocks.LAVA), "did not run"))
			.thenExecute(() -> {
				Testing.move(helper, player, Testing.pixel(BLOCK, 6.5, 2.0, 8.5));
				player.lookAt(EntityAnchorArgument.Anchor.EYES, helper.absoluteVec(Testing.pixel(BLOCK, 6.5, 0.5, 8.5)));
				player.gameMode.useItem(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
				helper.assertTrue(TinyItem.grow(player.getMainHandItem()).is(Items.LAVA_BUCKET) && TinyItem.isTiny(player.getMainHandItem()),
					"nothing scooped: " + player.getMainHandItem());
				helper.assertTrue(!at(helper, 6, 0, 8).getFluidState().isSource(), "the source is still there");
			})
			// Without its source the rest drains away.
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 7, 0, 8).isAir() && at(helper, 8, 0, 8).isAir(), "did not drain"))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = BATCH)
	public void littleLavaBurnsTinyPlayersAndThings(GameTestHelper helper) {
		floor(helper);
		channel(helper, 8, 8);
		set(helper, 8, 0, 8, Blocks.LAVA.defaultBlockState());
		Vec3 there = helper.absoluteVec(Testing.pixel(BLOCK, 8.5, 0.0, 8.5));
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8.5, 0.0, 8.5), Items.AIR);
		ItemEntity item = new ItemEntity(helper.getLevel(), there.x, there.y, there.z, TinyItem.shrink(new ItemStack(Items.STICK)), 0, 0, 0);
		helper.getLevel().addFreshEntity(item);
		for (int i = 0; i < 100; i++) {
			player.setPos(there);
			player.tick();
			player.doTick();
		}
		helper.assertTrue(player.isInLava(), "not in lava");
		helper.assertTrue(player.getHealth() <= player.getMaxHealth() - 4.0F, "lava hurts more than that: " + player.getHealth());
		helper.assertTrue(player.isOnFire(), "not on fire");
		helper.startSequence().thenWaitUntil(() -> helper.assertTrue(!item.isAlive(), "the stick did not burn up")).thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = BATCH)
	public void waterOntoALavaSourceMakesObsidian(GameTestHelper helper) {
		floor(helper);
		channel(helper, 8, 9);
		set(helper, 9, 0, 8, Blocks.STONE.defaultBlockState());
		ServerPlayer player = pourer(helper, Items.LAVA_BUCKET);
		clickFloor(helper, player, 8, 8);
		Testing.hold(player, Items.WATER_BUCKET, 1);
		clickTop(helper, player, 9, 0, 8);
		helper.startSequence().thenWaitUntil(() -> set(helper, 9, 0, 8, Blocks.AIR.defaultBlockState()))
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 8, 0, 8).is(Blocks.OBSIDIAN), "no obsidian: " + at(helper, 8, 0, 8)))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = BATCH)
	public void runningLavaAndWaterMakeCobblestone(GameTestHelper helper) {
		floor(helper);
		channel(helper, 4, 12);
		set(helper, 4, 0, 8, Blocks.LAVA.defaultBlockState());
		set(helper, 12, 0, 8, Blocks.WATER.defaultBlockState());
		helper.startSequence().thenWaitUntil(() -> {
			boolean cobble = false;
			for (int x = 5; x < 12; x++) {
				cobble |= at(helper, x, 0, 8).is(Blocks.COBBLESTONE);
			}
			helper.assertTrue(cobble, "no cobblestone");
			helper.assertTrue(at(helper, 4, 0, 8).is(Blocks.LAVA) && at(helper, 12, 0, 8).is(Blocks.WATER), "a source was lost");
		}).thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = BATCH)
	public void bigLavaRunsIntoADugHole(GameTestHelper helper) {
		floor(helper);
		BlockPos lava = BLOCK.west();
		helper.setBlock(BLOCK, Blocks.COBBLESTONE);
		helper.setBlock(BLOCK.north(), Blocks.STONE);
		helper.setBlock(BLOCK.south(), Blocks.STONE);
		helper.setBlock(lava.north(), Blocks.STONE);
		helper.setBlock(lava.south(), Blocks.STONE);
		helper.setBlock(lava.west(), Blocks.STONE);
		helper.setBlock(lava, Blocks.LAVA);
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		for (int x = 0; x < 3; x++) {
			pixels.set(first(helper, BLOCK).offset(x, 4, 8), Pixel.AIR);
		}
		pixels.updateNeighbours();
		helper.assertTrue(pixels.write(), "could not dig");
		helper.startSequence().thenWaitUntil(() -> helper.assertTrue(at(helper, 1, 4, 8).is(Blocks.LAVA), "no lava ran in: " + at(helper, 0, 4, 8)))
			.thenExecute(() -> helper.assertTrue(helper.getBlockState(lava).is(Blocks.LAVA), "the big lava is gone"))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = BATCH)
	public void waterAgainstBigLavaTurnsToObsidian(GameTestHelper helper) {
		floor(helper);
		BlockPos lava = BLOCK.west();
		helper.setBlock(lava.north(), Blocks.STONE);
		helper.setBlock(lava.south(), Blocks.STONE);
		helper.setBlock(lava.west(), Blocks.STONE);
		helper.setBlock(lava, Blocks.LAVA);
		ServerPlayer player = pourer(helper, Items.WATER_BUCKET);
		// Close enough to reach to the edge of the block.
		Testing.move(helper, player, Testing.pixel(BLOCK, 2.5, 0.0, 11.5));
		clickFloor(helper, player, 0, 8);
		helper.assertTrue(at(helper, 0, 0, 8).is(Blocks.WATER), "not poured: " + at(helper, 0, 0, 8));
		helper.startSequence().thenWaitUntil(() -> helper.assertTrue(at(helper, 0, 0, 8).is(Blocks.OBSIDIAN), "no obsidian: " + at(helper, 0, 0, 8)))
			.thenExecute(() -> helper.assertTrue(helper.getBlockState(lava).is(Blocks.LAVA), "the big lava is gone"))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = BATCH)
	public void lavaFallingIntoBigWaterTurnsToStone(GameTestHelper helper) {
		floor(helper);
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			helper.setBlock(BLOCK.below().relative(direction), Blocks.STONE);
		}
		helper.setBlock(BLOCK.below(), Blocks.WATER);
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		pixels.set(first(helper, BLOCK).offset(8, 0, 8), Pixel.built(Blocks.LAVA.defaultBlockState()));
		pixels.updateNeighbours();
		helper.assertTrue(pixels.write(), "could not pour");
		helper.startSequence().thenWaitUntil(() -> helper.assertTrue(at(helper, 8, 0, 8).is(Blocks.STONE), "no stone: " + at(helper, 8, 0, 8)))
			.thenExecute(() -> helper.assertTrue(helper.getBlockState(BLOCK.below()).is(Blocks.WATER), "the big water is gone"))
			.thenSucceed();
	}

	/** The edge of the water is where it would run out over its own surface, so that is looked after in another way. */
	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = BATCH)
	public void lavaFallingOntoTheEdgeOfBigWaterTurnsToStone(GameTestHelper helper) {
		floor(helper);
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			helper.setBlock(BLOCK.below().relative(direction), Blocks.STONE);
		}
		helper.setBlock(BLOCK.below(), Blocks.WATER);
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		pixels.set(first(helper, BLOCK).offset(0, 3, 8), Pixel.built(Blocks.LAVA.defaultBlockState()));
		pixels.updateNeighbours();
		helper.assertTrue(pixels.write(), "could not pour");
		helper.startSequence().thenWaitUntil(() -> helper.assertTrue(at(helper, 0, 0, 8).is(Blocks.STONE), "no stone: " + at(helper, 0, 0, 8)))
			.thenExecute(() -> helper.assertTrue(helper.getBlockState(BLOCK.below()).is(Blocks.WATER), "the big water is gone"))
			.thenSucceed();
	}

	/** With a lamp in there the block is looked after already, so nothing tells the lava to look again but the digging. */
	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = BATCH)
	public void bigLavaRunsIntoAHoleDugNextToALittleLamp(GameTestHelper helper) {
		floor(helper);
		BlockPos lava = BLOCK.west();
		helper.setBlock(BLOCK, Blocks.COBBLESTONE);
		helper.setBlock(BLOCK.north(), Blocks.STONE);
		helper.setBlock(BLOCK.south(), Blocks.STONE);
		helper.setBlock(lava.north(), Blocks.STONE);
		helper.setBlock(lava.south(), Blocks.STONE);
		helper.setBlock(lava.west(), Blocks.STONE);
		set(helper, 12, 4, 8, Blocks.REDSTONE_LAMP.defaultBlockState());
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> helper.setBlock(lava, Blocks.LAVA))
			.thenIdle(40)
			.thenExecute(() -> {
				PixelLevel pixels = new PixelLevel(helper.getLevel());
				for (int x = 0; x < 3; x++) {
					pixels.set(first(helper, BLOCK).offset(x, 4, 8), Pixel.AIR);
				}
				pixels.updateNeighbours();
				helper.assertTrue(pixels.write(), "could not dig");
			})
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 1, 4, 8).is(Blocks.LAVA), "no lava ran in: " + at(helper, 0, 4, 8)))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, timeoutTicks = TIMEOUT, batch = BATCH)
	public void bigLavaRunsIntoAHoleThatWasThereBeforeNextToALittleLamp(GameTestHelper helper) {
		floor(helper);
		BlockPos lava = BLOCK.west();
		helper.setBlock(BLOCK, Blocks.COBBLESTONE);
		helper.setBlock(BLOCK.north(), Blocks.STONE);
		helper.setBlock(BLOCK.south(), Blocks.STONE);
		helper.setBlock(lava.north(), Blocks.STONE);
		helper.setBlock(lava.south(), Blocks.STONE);
		helper.setBlock(lava.west(), Blocks.STONE);
		set(helper, 12, 4, 8, Blocks.REDSTONE_LAMP.defaultBlockState());
		set(helper, 0, 4, 8, Blocks.AIR.defaultBlockState());
		set(helper, 1, 4, 8, Blocks.AIR.defaultBlockState());
		helper.startSequence()
			.thenIdle(40)
			.thenExecute(() -> helper.setBlock(lava, Blocks.LAVA))
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 1, 4, 8).is(Blocks.LAVA), "no lava ran in: " + at(helper, 0, 4, 8)))
			.thenSucceed();
	}

	@GameTest(template = EMPTY, batch = BATCH)
	public void littleLavaSetsLittleWoodAlight(GameTestHelper helper) {
		floor(helper);
		for (int x = 5; x < 12; x++) {
			for (int z = 5; z < 12; z++) {
				set(helper, x, 0, z, Blocks.OAK_PLANKS.defaultBlockState());
			}
		}
		set(helper, 8, 0, 8, Blocks.LAVA.defaultBlockState());
		BlockPos block = helper.absolutePos(BLOCK);
		boolean burning = false;
		// Its turn comes about once a minute, so it is given a good many at once.
		for (int i = 0; i < 200 && !burning; i++) {
			helper.getLevel().getBlockState(block).randomTick(helper.getLevel(), block, helper.getLevel().random);
			burning = Pixels.read(helper.getLevel(), block).hasFire();
		}
		helper.assertTrue(burning, "nothing caught");
		helper.succeed();
	}
}
