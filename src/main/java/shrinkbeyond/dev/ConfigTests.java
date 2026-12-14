package shrinkbeyond.dev;

import static shrinkbeyond.dev.Testing.EMPTY;
import static shrinkbeyond.dev.Testing.survivor;
import static shrinkbeyond.dev.Testing.tiny;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.config.Limits;
import shrinkbeyond.config.Settings;
import shrinkbeyond.config.Settings.Victims;
import shrinkbeyond.depth.Journey;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.giant.Orbit;
import shrinkbeyond.giant.Stomping;
import shrinkbeyond.home.LittleHomes;
import shrinkbeyond.size.TinySize;

/** What server owners can turn off. The settings are the same for the whole server, so each test puts them back before anything else gets to run. */
@GameTestNamespace(ShrinkBeyond.ID)
public class ConfigTests {
	private static final String YARD = "shrinkbeyond:yard";
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	private static final Vec3 OPEN = new Vec3(2.5, 2.0, 2.5);
	private static final int MIDDLE = 12;
	private static final int GROUND = 3;

	private static Settings sizes(double biggest, double smallest) {
		return with(biggest, smallest, true, true, Victims.EVERYONE, true, true);
	}

	private static Settings with(double biggest, double smallest, boolean burstOut, boolean breakBlocks, Victims victims, boolean gaps, boolean pickUp) {
		return new Settings(biggest, smallest, burstOut, breakBlocks, victims, 3000, gaps, pickUp, 100);
	}

	private static void under(Settings settings, Runnable test) {
		Settings before = Settings.ofServer();
		Settings.setOnServer(settings);
		try {
			test.run();
		} finally {
			Settings.setOnServer(before);
		}
	}

	private static boolean eats(ServerPlayer player, Item food) {
		player.stopUsingItem();
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(food, 2));
		player.startUsingItem(InteractionHand.MAIN_HAND);
		boolean eating = player.isUsingItem();
		player.stopUsingItem();
		return eating;
	}

	private static void floor(GameTestHelper helper) {
		for (BlockPos pos : BlockPos.betweenClosed(0, 1, 0, 4, 1, 4)) {
			helper.setBlock(pos, Blocks.STONE);
		}
	}

	/** Solid rock with one block of air in it. */
	private static void rock(GameTestHelper helper) {
		for (BlockPos pos : BlockPos.betweenClosed(0, 1, 0, 4, 5, 4)) {
			helper.setBlock(pos, Blocks.STONE);
		}
		helper.setBlock(BLOCK, Blocks.AIR);
	}

	private static ServerPlayer giant(GameTestHelper helper, double scale) {
		for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 23, GROUND - 1, 23)) {
			helper.setBlock(pos, pos.getY() == GROUND - 1 ? Blocks.GRASS_BLOCK : Blocks.DIRT);
		}
		ServerPlayer player = survivor(helper, new Vec3(MIDDLE + 0.5, GROUND, MIDDLE + 0.5), Items.AIR);
		GiantSize.setScale(player, scale);
		player.refreshDimensions();
		return player;
	}

	private static void finish(ServerPlayer player) {
		while (GiantSize.isChanging(player)) {
			GiantSize.advance(player);
			player.refreshDimensions();
		}
		TinySize.finishChanging(player);
		player.refreshDimensions();
	}

	private static void assertScale(GameTestHelper helper, ServerPlayer player, double scale) {
		helper.assertTrue(Math.abs(player.getScale() / scale - 1.0) < 0.01, "they should be " + scale + " big, not " + player.getScale());
	}

	@GameTest(structure = EMPTY)
	public static void aNewFileChangesNothing(GameTestHelper helper) {
		helper.assertValueEqual(Settings.ofServer(), Settings.DEFAULT, "what a new file says");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void playersHearAllOfIt(GameTestHelper helper) {
		Settings settings = new Settings(GiantSize.BIG, TinySize.SPECK_SCALE, false, true, Victims.CREATURES, 450, true, false, 35);
		RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
		Settings.STREAM_CODEC.encode(buffer, settings);
		helper.assertValueEqual(Settings.STREAM_CODEC.decode(buffer), settings, "what arrives");
		helper.assertValueEqual(buffer.readableBytes(), 0, "bytes left over");
		helper.succeed();
	}

	@GameTest(structure = YARD, skyAccess = true)
	public static void nobodyGetsBiggerThanAllowed(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 1.0);
		under(sizes(1.0, 0.0), () -> {
			helper.assertFalse(eats(player, Items.BROWN_MUSHROOM), "a brown mushroom should stay uneaten without giants");
			helper.assertTrue(eats(player, Items.RED_MUSHROOM), "getting smaller has nothing to do with it");
			helper.assertFalse(GiantSize.grow(player) || GiantSize.isChanging(player), "grew into a giant");
		});
		under(sizes(GiantSize.BIG, 0.0), () -> {
			helper.assertTrue(eats(player, Items.BROWN_MUSHROOM), "the first size is allowed");
			helper.assertTrue(GiantSize.grow(player), "did not grow");
			helper.assertFalse(Limits.canGrow(player), "they are on their way to the last size");
			finish(player);
			assertScale(helper, player, GiantSize.BIG);
			helper.assertFalse(eats(player, Items.BROWN_MUSHROOM), "this one would do nothing");
			GiantSize.press(player, false);
			helper.assertFalse(GiantSize.isChanging(player), "the key goes no further either");
		});
		GiantSize.setScale(player, GiantSize.COLOSSAL);
		under(sizes(GiantSize.COLOSSAL, 0.0), () -> helper.assertFalse(Limits.canGrow(player) || Orbit.canEnter(player), "there should be nothing after this"));
		helper.assertTrue(Limits.canGrow(player), "there usually is");
		helper.succeed();
	}

	@GameTest(structure = YARD, skyAccess = true)
	public static void giantsGoBackToWhatIsAllowed(GameTestHelper helper) {
		ServerPlayer player = giant(helper, GiantSize.HUGE);
		under(sizes(GiantSize.HUGE, 0.0), () -> {
			Limits.keep(player);
			helper.assertFalse(GiantSize.isChanging(player), "they are fine as they are");
		});
		under(sizes(1.0, 0.0), () -> {
			Limits.keep(player);
			finish(player);
			assertScale(helper, player, GiantSize.BIG);
			Limits.keep(player);
			finish(player);
			assertScale(helper, player, 1.0);
			Limits.keep(player);
			helper.assertFalse(GiantSize.isGiant(player) || GiantSize.isChanging(player), "and there it ends");
		});
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void nobodyGetsSmallerThanAllowed(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = survivor(helper, OPEN, Items.AIR);
		under(sizes(Settings.NO_LIMIT, 1.0), () -> {
			helper.assertFalse(eats(player, Items.RED_MUSHROOM), "a red mushroom should stay uneaten");
			Journey.smaller(player);
			helper.assertFalse(TinySize.isChanging(player), "shrank");
		});
		under(sizes(Settings.NO_LIMIT, TinySize.TINY_SCALE), () -> {
			helper.assertTrue(eats(player, Items.RED_MUSHROOM), "tiny is allowed");
			Journey.smaller(player);
			finish(player);
			assertScale(helper, player, TinySize.TINY_SCALE);
			helper.assertFalse(eats(player, Items.RED_MUSHROOM), "this one would do nothing");
			Journey.smaller(player);
			helper.assertFalse(TinySize.isChanging(player), "got even smaller");
			helper.assertTrue(eats(player, Items.BROWN_MUSHROOM), "back up there is always a way");
		});
		under(sizes(1.0, TinySize.SPECK_SCALE), () -> {
			Journey.smaller(player);
			finish(player);
			assertScale(helper, player, TinySize.SPECK_SCALE);
			helper.assertFalse(Limits.canShrink(player), "there should be nothing after this");
			helper.assertTrue(Limits.canGrow(player), "without giants they still get back to normal");
		});
		helper.assertTrue(Limits.canShrink(player), "there usually is");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void theTinyGoBackWhereThereIsRoom(GameTestHelper helper) {
		rock(helper);
		ServerPlayer player = tiny(helper, OPEN, Items.AIR);
		TinySize.setScale(player, TinySize.SPECK_SCALE);
		player.refreshDimensions();
		under(sizes(Settings.NO_LIMIT, 1.0), () -> {
			Limits.keep(player);
			finish(player);
			assertScale(helper, player, TinySize.TINY_SCALE);
			Limits.keep(player);
			helper.assertFalse(TinySize.isChanging(player), "they should not break out of their home for it");
			helper.assertTrue(TinySize.canGrow(player, null), "though they can if they want to");
			for (int up = 1; up <= 3; up++) {
				helper.setBlock(BLOCK.above(up), Blocks.AIR);
			}
			Limits.keep(player);
			finish(player);
			assertScale(helper, player, 1.0);
			helper.assertBlockPresent(Blocks.STONE, BLOCK.north());
		});
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void withoutBurstingTheTinyNeedRoom(GameTestHelper helper) {
		rock(helper);
		ServerPlayer player = tiny(helper, OPEN, Items.AIR);
		under(with(Settings.NO_LIMIT, 0.0, false, true, Victims.EVERYONE, true, true), () -> {
			helper.assertFalse(Journey.hasRoomToGrow(player), "there is no room");
			helper.assertFalse(Journey.bigger(player), "burst out");
			helper.setBlock(BLOCK.above(), Blocks.AIR);
			helper.assertTrue(Journey.hasRoomToGrow(player), "now there is");
		});
		helper.setBlock(BLOCK.above(), Blocks.STONE);
		helper.assertTrue(Journey.hasRoomToGrow(player), "they usually burst out");

		helper.setBlock(BLOCK, Blocks.CHEST);
		under(with(Settings.NO_LIMIT, 0.0, false, true, Victims.EVERYONE, true, true), () -> {
			helper.assertFalse(Journey.bigger(player), "burst a chest");
			helper.assertBlockPresent(Blocks.CHEST, BLOCK);
		});
		helper.succeed();
	}

	@GameTest(structure = YARD, skyAccess = true)
	public static void withoutBurstingGiantsNeedRoom(GameTestHelper helper) {
		ServerPlayer player = giant(helper, 1.0);
		for (BlockPos pos : BlockPos.betweenClosed(0, GROUND, 0, 23, GROUND + 16, 23)) {
			if (pos.getX() != MIDDLE || pos.getZ() != MIDDLE || pos.getY() > GROUND + 1) {
				helper.setBlock(pos, Blocks.OAK_PLANKS);
			}
		}
		under(with(Settings.NO_LIMIT, 0.0, false, true, Victims.EVERYONE, true, true), () ->
			helper.assertFalse(GiantSize.grow(player), "grew through planks"));
		helper.assertTrue(GiantSize.roomToGrow(player).isPresent(), "they usually do");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void giantsLeaveBlocksOrCreaturesAlone(GameTestHelper helper) {
		ServerPlayer player = giant(helper, GiantSize.HUGE);
		BlockPos ground = new BlockPos(MIDDLE, GROUND - 1, MIDDLE);
		Chicken spared = helper.spawnWithNoFreeWill(EntityTypes.CHICKEN, new BlockPos(MIDDLE, GROUND, MIDDLE));
		under(with(Settings.NO_LIMIT, 0.0, true, false, Victims.NOBODY, true, true), () -> {
			Stomping.land(player, 20.0);
			helper.assertTrue(spared.isAlive(), "nobody should be hurt");
			helper.assertBlockPresent(Blocks.GRASS_BLOCK, ground);
		});
		under(with(Settings.NO_LIMIT, 0.0, true, false, Victims.CREATURES, true, true), () -> {
			Stomping.land(player, 20.0);
			helper.assertFalse(spared.isAlive(), "creatures should be hurt");
			helper.assertBlockPresent(Blocks.GRASS_BLOCK, ground);
		});
		Chicken other = helper.spawnWithNoFreeWill(EntityTypes.CHICKEN, new BlockPos(MIDDLE, GROUND, MIDDLE));
		under(with(Settings.NO_LIMIT, 0.0, true, true, Victims.NOBODY, true, true), () -> {
			Stomping.land(player, 20.0);
			helper.assertTrue(other.isAlive(), "a crater should hurt nobody");
			helper.assertFalse(helper.getBlockState(ground).is(Blocks.GRASS_BLOCK), "there should be a crater");
		});
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void giantsHurtNoPlayers(GameTestHelper helper) {
		ServerPlayer player = giant(helper, GiantSize.HUGE);
		ServerPlayer friend = Testing.ready(helper.makeMockServerPlayerInLevel());
		friend.setGameMode(GameType.SURVIVAL);
		friend.setPos(player.position().add(1.0, 0.0, 0.0));
		try {
			float health = friend.getHealth();
			under(with(Settings.NO_LIMIT, 0.0, true, false, Victims.CREATURES, true, true), () -> Stomping.land(player, 20.0));
			helper.assertValueEqual(friend.getHealth(), health, "health of a friend next to it");
		} finally {
			helper.getLevel().getServer().getPlayerList().remove(friend);
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void gapsKeepTheTinyOut(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.OAK_FENCE);
		helper.setBlock(BLOCK.east(), Blocks.OAK_FENCE);
		helper.setBlock(BLOCK.west(), Blocks.OAK_FENCE);
		// Under the rails.
		ServerPlayer player = tiny(helper, Testing.pixel(BLOCK, 3.0, 0.0, 8.0), Items.AIR);
		helper.assertTrue(helper.getLevel().noCollision(player), "they usually fit under there");
		under(with(Settings.NO_LIMIT, 0.0, true, true, Victims.EVERYONE, false, true), () -> {
			helper.assertFalse(helper.getLevel().noCollision(player), "the fence should be closed");
			Testing.move(helper, player, Testing.pixel(BLOCK, 3.0, 16.0, 8.0));
			helper.assertTrue(helper.getLevel().noCollision(player), "on top of it there is nothing in the way");

			helper.setBlock(BLOCK, Blocks.COPPER_GRATE.weathering().unaffected());
			for (int x = 0; x < 16; x++) {
				for (int y = 0; y < 16; y++) {
					Testing.move(helper, player, Testing.pixel(BLOCK, x + 0.5, y, 8.0));
					helper.assertFalse(helper.getLevel().noCollision(player), "the grate should be closed at " + x + ", " + y);
				}
			}
		});
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void nobodyIsPickedUpUnasked(GameTestHelper helper) {
		floor(helper);
		ServerPlayer big = survivor(helper, OPEN, Items.AIR);
		ServerPlayer small = tiny(helper, OPEN.add(0.6, 0.0, 0.0), Items.AIR);
		under(with(Settings.NO_LIMIT, 0.0, true, true, Victims.EVERYONE, true, false), () -> {
			big.interactOn(small, InteractionHand.MAIN_HAND, Vec3.ZERO);
			helper.assertFalse(small.isPassenger(), "picked up");
			small.interactOn(big, InteractionHand.MAIN_HAND, Vec3.ZERO);
			helper.assertTrue(small.getVehicle() == big, "climbing up should still work");
		});
		small.stopRiding();
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void onlySomeHomesAreBuilt(GameTestHelper helper) {
		int some = 0;
		for (int x = 0; x < 100; x++) {
			for (int z = 0; z < 100; z++) {
				ChunkPos chunk = new ChunkPos(x - 50, z - 50);
				helper.assertFalse(LittleHomes.isWanted(47L, chunk, 0), "one at 0 percent");
				helper.assertTrue(LittleHomes.isWanted(47L, chunk, 100), "one missing at 100 percent");
				boolean wanted = LittleHomes.isWanted(47L, chunk, 30);
				some += wanted ? 1 : 0;
				helper.assertTrue(!wanted || LittleHomes.isWanted(47L, chunk, 60), "one that is only there at 30 percent, not at 60");
			}
		}
		helper.assertTrue(Math.abs(some - 3000) < 300, "about 30 percent, not " + some / 100.0);
		helper.succeed();
	}
}
