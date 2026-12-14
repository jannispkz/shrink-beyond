package shrinkbeyond.dev;

import net.minecraft.world.item.DyeColor;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** Beds of two pixels: placing, digging, sleeping, coming back at them and blowing up. */
@GameTestNamespace(ShrinkBeyond.ID)
public class BedTests {
	private static final String EMPTY = Testing.EMPTY;
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	private static final int TIMEOUT = 1200;

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static BlockPos first(BlockPos block) {
		return new BlockPos(block.getX() * 16, block.getY() * 16, block.getZ() * 16);
	}

	private static void build(GameTestHelper helper, int x, int y, int z, BlockState state) {
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		pixels.set(first(helper.absolutePos(BLOCK)).offset(x, y, z), Pixel.built(state));
		pixels.updateNeighbours();
		helper.assertTrue(pixels.write(), "could not build");
	}

	private static BlockState at(GameTestHelper helper, BlockPos block, int x, int y, int z) {
		return Pixels.read(helper.getLevel(), helper.absolutePos(block)).get(x, y, z);
	}

	private static BlockState at(GameTestHelper helper, int z) {
		return at(helper, BLOCK, 4, 0, z);
	}

	/** How many tiny red beds lie around or are carried. */
	private static int beds(GameTestHelper helper, ServerPlayer player) {
		ItemStack wanted = TinyItem.shrink(new ItemStack(Items.BED.pick(DyeColor.RED)));
		int lying = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(1.5)).stream()
			.map(ItemEntity::getItem).filter(stack -> ItemStack.isSameItemSameComponents(stack, wanted)).mapToInt(ItemStack::getCount).sum();
		return lying + player.getInventory().getNonEquipmentItems().stream()
			.filter(stack -> ItemStack.isSameItemSameComponents(stack, wanted)).mapToInt(ItemStack::getCount).sum();
	}

	private static ServerPlayer player(GameTestHelper helper) {
		return Testing.tiny(helper, Testing.pixel(BLOCK, 4.5, 0, 6.0), Items.AIR);
	}

	/** A bed with its foot at pixel 8 along the middle of the block and its head beyond it, away from the player. */
	private static void place(GameTestHelper helper, ServerPlayer player, int z) {
		Testing.hold(player, Items.BED.pick(DyeColor.RED), 1);
		Testing.rightClick(player, Testing.hit(helper, BLOCK.below(), Direction.UP, 4.5, 16, z + 0.5));
	}

	private static void click(GameTestHelper helper, ServerPlayer player, int z) {
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 4.5, 0.55, z + 0.5));
	}

	private static void dig(GameTestHelper helper, ServerPlayer player, int z) {
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(4, 0, z), 1));
	}

	private static void time(ServerLevel level, long time) {
		Testing.setTime(level, time);
		level.updateSkyBrightness();
	}

	/** Runs something with this player in the world, putting the time of day back afterwards. */
	private static void inWorld(ServerLevel level, ServerPlayer player, Runnable test) {
		long before = level.getOverworldClockTime();
		level.addNewPlayer(player);
		try {
			test.run();
		} finally {
			level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
			time(level, before);
		}
	}

	@GameTest(structure = EMPTY)
	public static void aLittleBedIsOneBedInTwoPixels(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		place(helper, player, 8);
		helper.assertTrue(player.getMainHandItem().isEmpty(), "bed still in hand");
		helper.assertValueEqual(at(helper, 8).getValue(AbstractBedBlock.PART), BedPart.FOOT, "foot");
		helper.assertValueEqual(at(helper, 9).getValue(AbstractBedBlock.PART), BedPart.HEAD, "head");
		helper.assertValueEqual(at(helper, 9).getValue(AbstractBedBlock.FACING), Direction.SOUTH, "head away from the player");

		dig(helper, player, 9);
		helper.assertTrue(at(helper, 8).isAir() && at(helper, 9).isAir(), "half a bed left");
		helper.assertValueEqual(beds(helper, player), 1, "beds after digging the head");
		PixelActions.undo(player);
		helper.assertValueEqual(beds(helper, player), 0, "beds after undoing");
		helper.assertTrue(at(helper, 8).is(Blocks.BED.pick(DyeColor.RED)) && at(helper, 9).is(Blocks.BED.pick(DyeColor.RED)), "not put back whole");

		ServerPlayer other = player(helper);
		dig(helper, other, 8);
		helper.assertTrue(at(helper, 9).isAir(), "head left");
		helper.assertValueEqual(beds(helper, other), 1, "beds after digging the foot");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void sleepingInALittleBedMakesItHome(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		BlockPos block = helper.absolutePos(BLOCK);
		ServerPlayer player = player(helper);
		place(helper, player, 8);

		inWorld(level, player, () -> {
			time(level, 6000);
			click(helper, player, 8);
			helper.assertFalse(player.isSleeping(), "no sleeping by day");
			helper.assertValueEqual(Testing.home(player), block, "home by day, as with a big bed");

			time(level, 18000);
			click(helper, player, 8);
			helper.assertTrue(player.isSleeping(), "should sleep at night");
			helper.assertTrue(at(helper, 9).getValue(AbstractBedBlock.OCCUPIED) && at(helper, 8).getValue(AbstractBedBlock.OCCUPIED), "not occupied");
			Vec3 lying = player.position().subtract(Vec3.atLowerCornerOf(block)).scale(16);
			helper.assertTrue(Math.abs(lying.x - 4.5) < 0.01 && lying.y > 0.4 && lying.y < 1 && lying.z > 7.5 && lying.z < 9, "not on the bed but at " + lying);
			helper.assertValueEqual(player.getBedOrientation(), Direction.SOUTH, "head towards the head of the bed");
			player.doTick();
			helper.assertTrue(player.isSleeping(), "should stay asleep");

			ServerPlayer other = player(helper);
			click(helper, other, 9);
			helper.assertFalse(other.isSleeping(), "two in one little bed");

			player.stopSleepInBed(true, true);
			helper.assertFalse(at(helper, 9).getValue(AbstractBedBlock.OCCUPIED), "still occupied after getting up");
			helper.assertFalse(at(helper, 8).getValue(AbstractBedBlock.OCCUPIED), "foot still occupied");

			click(helper, player, 9);
			helper.assertTrue(player.isSleeping(), "again");
			dig(helper, player(helper), 8);
			player.doTick();
			helper.assertFalse(player.isSleeping(), "sleeping in a bed that is gone");
		});
		helper.assertTrue(player.findRespawnPositionAndUseSpawnBlock(true, TeleportTransition.DO_NOTHING).missingRespawnBlock(), "home without a bed");
		place(helper, player(helper), 8);
		TeleportTransition back = player.findRespawnPositionAndUseSpawnBlock(true, TeleportTransition.DO_NOTHING);
		helper.assertFalse(back.missingRespawnBlock(), "not coming back at the bed");
		helper.assertTrue(back.position().distanceTo(Vec3.atCenterOf(block)) < 3.0, "back too far off: " + back.position());
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleBedInANicheIsSleptInLyingDown(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		ServerPlayer player = player(helper);
		place(helper, player, 8);
		for (int z = 8; z <= 9; z++) {
			build(helper, 3, 0, z, Blocks.OAK_PLANKS.defaultBlockState());
			build(helper, 3, 1, z, Blocks.OAK_PLANKS.defaultBlockState());
			build(helper, 5, 0, z, Blocks.OAK_PLANKS.defaultBlockState());
			build(helper, 5, 1, z, Blocks.OAK_PLANKS.defaultBlockState());
			build(helper, 4, 2, z, Blocks.OAK_PLANKS.defaultBlockState());
		}
		inWorld(level, player, () -> {
			time(level, 18000);
			click(helper, player, 8);
			helper.assertTrue(player.isSleeping(), "should sleep at night");
			for (int tick = 0; tick < 5; tick++) {
				player.tick();
				player.doTick();
			}
			helper.assertTrue(player.isSleeping(), "should stay asleep");
			helper.assertValueEqual(player.getPose(), Pose.SLEEPING, "lying down");
			helper.assertTrue(player.getEyeHeight() < 0.2F / 16.0F + 1.0E-4F, "with the eyes on the pillow, not " + player.getEyeHeight() * 16.0F + " above it");
		});
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aLittleBedIsFreeWhenNobodyLiesInIt(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		ServerPlayer player = player(helper);
		place(helper, player, 8);
		inWorld(level, player, () -> {
			time(level, 18000);
			click(helper, player, 8);
			helper.assertTrue(player.isSleeping(), "should sleep at night");
			ServerPlayer friend = Testing.survivor(helper, new Vec3(2.5, 2.0, 1.5), Items.AIR);
			friend.interactOn(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
			helper.assertTrue(player.getVehicle() == friend, "not picked up");
			helper.assertFalse(player.isSleeping(), "asleep on a shoulder");
			helper.assertFalse(at(helper, 9).getValue(AbstractBedBlock.OCCUPIED), "occupied after being carried off");
			player.stopRiding();

			Testing.move(helper, player, Testing.pixel(BLOCK, 4.5, 0, 6.0));
			click(helper, player, 8);
			helper.assertTrue(player.isSleeping(), "should sleep again");
			ServerPlayer digger = player(helper);
			dig(helper, digger, 8);
			player.doTick();
			helper.assertFalse(player.isSleeping(), "sleeping in a bed that is gone");
			Testing.move(helper, player, Testing.pixel(BLOCK, 12.5, 0, 12.5));
			PixelActions.undo(digger);
			helper.assertTrue(at(helper, 9).is(Blocks.BED.pick(DyeColor.RED)), "the bed did not come back");
			Testing.move(helper, player, Testing.pixel(BLOCK, 4.5, 0, 6.0));
			click(helper, player, 8);
			helper.assertTrue(player.isSleeping(), "nobody can sleep in a bed that was dug and undone");
		});
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void gettingUpFreesTheRightBed(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		BlockState bed = Blocks.BED.pick(DyeColor.RED).defaultBlockState();
		// Head, foot and the way it points: one beside the first the other way around, and one with its foot against that of the first.
		int[][] heads = {{4, 9}, {5, 8}, {4, 6}};
		Direction[] ways = {Direction.SOUTH, Direction.NORTH, Direction.NORTH};
		PixelLevel pixels = new PixelLevel(level);
		for (int i = 0; i < 3; i++) {
			BlockPos head = first(helper.absolutePos(BLOCK)).offset(heads[i][0], 0, heads[i][1]);
			pixels.set(head, Pixel.built(bed.setValue(AbstractBedBlock.FACING, ways[i]).setValue(AbstractBedBlock.PART, BedPart.HEAD)));
			pixels.set(head.relative(ways[i].getOpposite()), Pixel.built(bed.setValue(AbstractBedBlock.FACING, ways[i])));
		}
		helper.assertTrue(pixels.write(), "could not build");
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		inWorld(level, player, () -> {
			time(level, 18000);
			for (int i = 0; i < 3; i++) {
				Testing.move(helper, player, Testing.pixel(BLOCK, 6.5, 0, 7.5));
				Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, heads[i][0] + 0.5, 0.55, heads[i][1] + 0.5));
				helper.assertTrue(player.isSleeping(), "not asleep in bed " + i);
				helper.assertValueEqual(player.getBedOrientation(), ways[i], "the way they lie in bed " + i);
				player.stopSleepInBed(true, true);
				for (int j = 0; j < 3; j++) {
					helper.assertFalse(at(helper, BLOCK, heads[j][0], 0, heads[j][1]).getValue(AbstractBedBlock.OCCUPIED), "bed " + j + " occupied after sleeping in " + i);
				}
			}
		});
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aBedBesideItIsNotTheirs(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		BlockState bed = Blocks.BED.pick(DyeColor.RED).defaultBlockState().setValue(AbstractBedBlock.FACING, Direction.SOUTH);
		PixelLevel pixels = new PixelLevel(level);
		for (int x = 4; x < 6; x++) {
			pixels.set(first(helper.absolutePos(BLOCK)).offset(x, 0, 8), Pixel.built(bed));
			pixels.set(first(helper.absolutePos(BLOCK)).offset(x, 0, 9), Pixel.built(bed.setValue(AbstractBedBlock.PART, BedPart.HEAD)));
		}
		pixels.write();
		helper.assertTrue(at(helper, BLOCK, 5, 0, 9).is(Blocks.BED.pick(DyeColor.RED)) && at(helper, 8).is(Blocks.BED.pick(DyeColor.RED)), "could not build");
		ServerPlayer player = player(helper);
		inWorld(level, player, () -> {
			time(level, 18000);
			click(helper, player, 8);
			helper.assertTrue(player.isSleeping(), "should sleep at night");
			player.doTick();
			helper.assertTrue(player.isSleeping(), "should stay asleep");
			dig(helper, player(helper), 8);
			player.doTick();
			helper.assertFalse(player.isSleeping(), "sleeping in the bed beside theirs");
		});
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void noSleepingWithSomethingOnTheLittleBed(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		place(helper, player, 8);
		build(helper, 4, 1, 9, Blocks.STONE.defaultBlockState());
		inWorld(helper.getLevel(), player, () -> {
			time(helper.getLevel(), 18000);
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 4.5, 0.55, 8.5));
			helper.assertFalse(player.isSleeping(), "slept under stone");
		});
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleBedAcrossTwoBlocksStays(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		Testing.move(helper, player, Testing.pixel(BLOCK, 4.5, 0, 13.0));
		place(helper, player, 15);
		BlockPos next = BLOCK.south();
		helper.assertTrue(at(helper, next, 4, 0, 0).is(Blocks.BED.pick(DyeColor.RED)), "no head in the next block");
		helper.startSequence()
			.thenIdle(40)
			.thenExecute(() -> {
				helper.assertTrue(at(helper, 15).is(Blocks.BED.pick(DyeColor.RED)), "foot gone");
				helper.assertTrue(at(helper, next, 4, 0, 0).is(Blocks.BED.pick(DyeColor.RED)), "head gone");
				helper.assertValueEqual(beds(helper, player), 0, "beds dropped");
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittlePistonBreaksALittleBedOnce(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		place(helper, player, 8);
		build(helper, 3, 0, 9, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> build(helper, 2, 0, 9, Blocks.REDSTONE_BLOCK.defaultBlockState()))
			.thenWaitUntil(() -> helper.assertTrue(!at(helper, 8).is(Blocks.BED.pick(DyeColor.RED)) && !at(helper, 9).is(Blocks.BED.pick(DyeColor.RED)), "still there"))
			.thenIdle(20)
			.thenExecute(() -> helper.assertValueEqual(beds(helper, player), 1, "beds"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = 600)
	public static void aLittleBedBlowsUpInTheNether(GameTestHelper helper) {
		ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
		BlockPos block = new BlockPos(helper.absolutePos(BLOCK).getX(), 64, helper.absolutePos(BLOCK).getZ());
		nether.setChunkForced(block.getX() >> 4, block.getZ() >> 4, true);
		for (BlockPos around : BlockPos.betweenClosed(block.offset(-1, 0, -1), block.offset(1, 1, 1))) {
			nether.setBlockAndUpdate(around, Blocks.AIR.defaultBlockState());
		}
		PixelLevel pixels = new PixelLevel(nether);
		BlockState bed = Blocks.BED.pick(DyeColor.RED).defaultBlockState().setValue(AbstractBedBlock.FACING, Direction.SOUTH);
		pixels.set(first(block).offset(8, 4, 8), Pixel.built(bed));
		pixels.set(first(block).offset(8, 4, 9), Pixel.built(bed.setValue(AbstractBedBlock.PART, BedPart.HEAD)));
		for (int x = 4; x < 13; x++) {
			for (int z = 6; z < 13; z++) {
				pixels.set(first(block).offset(x, 3, z), Pixel.built(Blocks.OAK_PLANKS.defaultBlockState()));
			}
		}
		helper.assertTrue(pixels.write(), "could not build");
		int planks = Pixels.read(nether, block).count(Blocks.OAK_PLANKS.defaultBlockState());

		CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "tester"), false);
		ServerPlayer player = new ServerPlayer(nether.getServer(), nether, cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		player.connection = new ServerGamePacketListenerImpl(nether.getServer(), connection, player, cookie);
		Testing.ready(player);
		player.setGameMode(GameType.SURVIVAL);
		TinySize.setScale(player, TinySize.TINY_SCALE);
		player.refreshDimensions();
		player.setPos(block.getX() + 8.5 / 16, block.getY() + 4.0 / 16, block.getZ() + 5.0 / 16);
		Vec3 spot = new Vec3(block.getX() + 8.5 / 16, block.getY() + 4.55 / 16, block.getZ() + 8.5 / 16);
		player.gameMode.useItemOn(player, nether, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(spot, Direction.UP, block, false));

		helper.startSequence()
			.thenWaitUntil(() -> {
				PixelGrid now = Pixels.read(nether, block);
				helper.assertTrue(IntStream.range(0, PixelGrid.VOLUME).noneMatch(i -> now.get(i).is(Blocks.BED.pick(DyeColor.RED))), "bed still there");
				helper.assertTrue(now.count(Blocks.OAK_PLANKS.defaultBlockState()) < planks, "nothing little blew up");
			})
			.thenExecute(() -> {
				helper.assertFalse(player.isSleeping(), "slept in the nether");
				Item bedItem = TinyItem.shrink(new ItemStack(Items.BED.pick(DyeColor.RED))).getItem();
				helper.assertTrue(nether.getEntitiesOfClass(ItemEntity.class, new AABB(block).inflate(2.0)).stream()
					.noneMatch(item -> item.getItem().is(bedItem) && TinyItem.grow(item.getItem()).is(Items.BED.pick(DyeColor.RED))), "the bed was dropped");
				nether.setChunkForced(block.getX() >> 4, block.getZ() >> 4, false);
			})
			.thenSucceed();
	}
}
