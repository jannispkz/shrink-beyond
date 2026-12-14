package shrinkbeyond.dev;

import net.minecraft.world.item.DyeColor;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.storage.LevelData;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.entity.vehicle.minecart.Minecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.depth.Journey;
import shrinkbeyond.little.LittleThrown;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** Coming back to a little home, being further down, and changing size at awkward moments. */
@GameTestNamespace(ShrinkBeyond.ID)
public class HomeTests {
	private static final String EMPTY = Testing.EMPTY;
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);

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

	/** A closed room of planks inside one block, from pixel 2 to 11, with 3 pixels of air up from its floor. */
	private static void room(GameTestHelper helper) {
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		for (int x = 2; x <= 11; x++) {
			for (int z = 2; z <= 11; z++) {
				for (int y = 0; y <= 3; y++) {
					if (x == 2 || x == 11 || z == 2 || z == 11 || y == 3) {
						pixels.set(first(helper.absolutePos(BLOCK)).offset(x, y, z), Pixel.built(Blocks.OAK_PLANKS.defaultBlockState()));
					}
				}
			}
		}
		helper.assertTrue(pixels.write(), "could not build");
	}

	private static boolean inRoom(GameTestHelper helper, Vec3 spot) {
		Vec3 at = spot.subtract(Vec3.atLowerCornerOf(helper.absolutePos(BLOCK))).scale(16);
		return at.x > 3 && at.x < 11 && at.z > 3 && at.z < 11 && at.y >= 0 && at.y < 2;
	}

	/** A player in another world than the test, who is not added to it. */
	private static ServerPlayer elsewhere(ServerLevel level, Vec3 at) {
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "tester"), false);
		ServerPlayer player = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		player.connection = new ServerGamePacketListenerImpl(level.getServer(), connection, player, cookie);
		Testing.ready(player);
		player.setGameMode(GameType.SURVIVAL);
		player.setPos(at);
		return player;
	}

	private static ItemStack tiny(net.minecraft.world.item.Item item, int count) {
		return TinyItem.shrink(new ItemStack(item, count));
	}

	/** What the game does with someone who comes back from dying, as far as it matters here. */
	private static TeleportTransition comeBack(ServerPlayer player) {
		TinySize.setScale(player, 1.0);
		player.refreshDimensions();
		player.setHealth(0.0F);
		TeleportTransition back = player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING);
		player.setHealth(20.0F);
		player.setPos(back.position());
		ForgeEventFactory.firePlayerRespawnEvent(player, false);
		return back;
	}

	@GameTest(structure = EMPTY)
	public static void dyingWithALittleBedWakesYouTinyBesideIt(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 5.5, 0, 4.0), Items.AIR);
		Testing.hold(player, Items.BED.pick(DyeColor.RED), 1);
		Testing.rightClick(player, Testing.hit(helper, BLOCK.below(), Direction.UP, 5.5, 16, 6.5));
		helper.assertTrue(Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).get(5, 0, 6).is(Blocks.BED.pick(DyeColor.RED)), "no bed");
		room(helper);
		player.setRespawnPosition(new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(helper.getLevel().dimension(), helper.absolutePos(BLOCK), 0.0F, 0.0F), false), false);

		TeleportTransition back = comeBack(player);
		helper.assertFalse(back.missingRespawnBlock(), "did not come back to the bed");
		helper.assertTrue(inRoom(helper, back.position()), "not in the little house: " + back.position());
		helper.assertTrue(TinySize.isTiny(player), "should wake up tiny");
		helper.assertTrue(helper.getLevel().noCollision(player, player.getBoundingBox().deflate(1.0E-6)), "woke up inside something");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = 200)
	public static void aLittleRespawnAnchorIsAHomeInTheNether(GameTestHelper helper) {
		ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
		BlockPos block = new BlockPos(helper.absolutePos(BLOCK).getX(), 80, helper.absolutePos(BLOCK).getZ() + 32);
		nether.setChunkForced(block.getX() >> 4, block.getZ() >> 4, true);
		for (BlockPos around : BlockPos.betweenClosed(block.offset(-1, 0, -1), block.offset(1, 1, 1))) {
			nether.setBlockAndUpdate(around, Blocks.AIR.defaultBlockState());
		}
		PixelLevel pixels = new PixelLevel(nether);
		for (int x = 4; x < 13; x++) {
			for (int z = 4; z < 13; z++) {
				pixels.set(first(block).offset(x, 3, z), Pixel.built(Blocks.OAK_PLANKS.defaultBlockState()));
			}
		}
		pixels.set(first(block).offset(8, 4, 8), Pixel.built(Blocks.RESPAWN_ANCHOR.defaultBlockState()));
		helper.assertTrue(pixels.write(), "could not build");

		ServerPlayer player = elsewhere(nether, Vec3.atLowerCornerOf(block).add(8.5 / 16, 4.0 / 16, 6.0 / 16));
		TinySize.setScale(player, TinySize.TINY_SCALE);
		player.refreshDimensions();
		BlockHitResult hit = new BlockHitResult(Vec3.atLowerCornerOf(block).add(8.5 / 16, 5.0 / 16, 8.5 / 16), Direction.UP, block, false);
		Testing.rightClick(player, hit);
		helper.assertTrue(Testing.home(player) == null, "an empty anchor set a home");

		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.GLOWSTONE, 2));
		Testing.rightClick(player, hit);
		BlockState anchor = Pixels.read(nether, block).get(8, 4, 8);
		helper.assertValueEqual(anchor.getValue(RespawnAnchorBlock.CHARGE), 1, "charge");
		helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "glowstone left");

		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		Testing.rightClick(player, hit);
		helper.assertValueEqual(Testing.home(player), block, "home");

		TeleportTransition back = comeBack(player);
		helper.assertFalse(back.missingRespawnBlock(), "did not come back to the anchor");
		helper.assertTrue(TinySize.isTiny(player), "should come back tiny");
		helper.assertTrue(back.position().distanceTo(hit.getLocation()) < 0.3, "back too far off: " + back.position());
		helper.assertValueEqual(Pixels.read(nether, block).get(8, 4, 8).getValue(RespawnAnchorBlock.CHARGE), 0, "charge after coming back");
		helper.assertTrue(comeBack(player).missingRespawnBlock(), "came back to an empty anchor");
		nether.setChunkForced(block.getX() >> 4, block.getZ() >> 4, false);
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = 400)
	public static void furtherDownTinyThingsAreYourSize(GameTestHelper helper) {
		ServerLevel microbes = Depth.MICROBES.get(helper.getLevel().getServer());
		BlockPos at = new BlockPos(helper.absolutePos(BLOCK).getX(), 64, helper.absolutePos(BLOCK).getZ());
		microbes.setChunkForced(at.getX() >> 4, at.getZ() >> 4, true);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(microbes.isPositionEntityTicking(at), "not loaded yet"))
			.thenExecute(() -> {
				ServerPlayer player = elsewhere(microbes, Vec3.atCenterOf(at));
				helper.assertTrue(TinySize.usesTinyThings(player), "should count as tiny down there");

				ItemStack helmet = tiny(Items.IRON_HELMET, 1);
				helper.assertTrue(helmet.canEquip(EquipmentSlot.HEAD, player), "a tiny helmet should fit");
				player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
				player.doTick();
				helper.assertTrue(player.getItemBySlot(EquipmentSlot.CHEST).isEmpty(), "a normal chestplate stayed on");

				player.setPos(Vec3.atCenterOf(at));
				player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.SNOWBALL, 1));
				player.gameMode.useItem(player, microbes, player.getMainHandItem(), InteractionHand.MAIN_HAND);
				AABB around = new AABB(at).inflate(4.0);
				helper.assertValueEqual(microbes.getEntitiesOfClass(Snowball.class, around).size(), 1, "full size snowballs");

				ItemStack bow = tiny(Items.BOW, 1);
				player.setItemInHand(InteractionHand.MAIN_HAND, bow);
				player.getInventory().add(tiny(Items.ARROW, 1));
				bow.use(microbes, player, InteractionHand.MAIN_HAND);
				bow.releaseUsing(microbes, player, bow.getUseDuration(player) - 20);
				var arrows = microbes.getEntitiesOfClass(Arrow.class, around.inflate(4.0));
				helper.assertValueEqual(arrows.size(), 1, "arrows");
				helper.assertTrue(arrows.get(0).getType() == EntityTypes.ARROW, "not a full size arrow");
				helper.assertTrue(TinyItem.isTiny(arrows.get(0).getPickupItemStackOrigin()), "the arrow to pick up is not tiny");
				arrows.forEach(Arrow::discard);
				microbes.setChunkForced(at.getX() >> 4, at.getZ() >> 4, false);
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY)
	public static void leavingHalfWayThroughGrowingTakesTinyArmourOff(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = Testing.tiny(helper, new Vec3(2.5, 2.0, 2.5), Items.AIR);
		player.setItemSlot(EquipmentSlot.HEAD, tiny(Items.IRON_HELMET, 1));
		helper.assertTrue(TinySize.grow(player), "no room to grow");
		ForgeEventFactory.firePlayerLoggedOut(player);
		helper.assertFalse(TinySize.isTiny(player), "still tiny");
		helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "tiny helmet still on");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void changingSizeGetsYouOutOfACart(GameTestHelper helper) {
		floor(helper);
		Minecart cart = helper.spawn(EntityTypes.MINECART, new Vec3(2.5, 2.0, 2.5));
		ServerPlayer growing = Testing.tiny(helper, new Vec3(2.5, 2.0, 2.5), Items.AIR);
		helper.assertTrue(growing.startRiding(cart, true, true), "could not get in");
		cart.positionRider(growing);
		helper.assertTrue(TinySize.grow(growing), "no room to grow");
		helper.assertFalse(growing.isPassenger(), "grew in the seat");

		ServerPlayer shrinking = Testing.tiny(helper, new Vec3(2.5, 2.0, 2.5), Items.AIR);
		helper.assertTrue(shrinking.startRiding(cart, true, true), "could not get in");
		TinySize.shrink(shrinking);
		helper.assertFalse(shrinking.isPassenger(), "a speck in a cart");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = 200)
	public static void aPearlThrownTinyNeedsRoomForWhoeverGrew(GameTestHelper helper) {
		floor(helper);
		room(helper);
		ServerPlayer shut = Testing.tiny(helper, Testing.pixel(BLOCK, 6.5, 0, 6.5), Items.AIR);
		shut.setXRot(90.0F);
		LittleThrown.throwBy(shut, new ItemStack(Items.ENDER_PEARL));
		TinySize.setScale(shut, 1.0);
		Vec3 away = helper.absoluteVec(new Vec3(0.5, 2.0, 0.5));
		shut.setPos(away);

		ServerPlayer out = Testing.tiny(helper, new Vec3(4.5, 2.0, 4.5), Items.AIR);
		out.setXRot(90.0F);
		LittleThrown.throwBy(out, new ItemStack(Items.ENDER_PEARL));
		TinySize.setScale(out, 1.0);
		out.refreshDimensions();
		out.setPos(away);

		helper.runAfterDelay(60, () -> {
			helper.assertTrue(shut.position().distanceTo(away) < 0.01, "put a big body into a little house: " + shut.position());
			helper.assertTrue(out.position().distanceTo(away) > 1.0, "the pearl did not take them along");
			helper.assertTrue(helper.getLevel().noCollision(out, out.getBoundingBox().deflate(1.0E-5)), "landed inside something");
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY)
	public static void trophiesStayThroughDying(GameTestHelper helper) {
		ServerPlayer player = Testing.survivor(helper, new Vec3(2.5, 2.0, 2.5), Items.AIR);
		// As older worlds saved it.
		player.getPersistentData().putInt("shrinkbeyond:trophies", 3);
		ForgeEventFactory.firePlayerLoggedIn(player);

		ServerPlayer back = Testing.survivor(helper, new Vec3(2.5, 2.0, 2.5), Items.AIR);
		back.restoreFrom(player, false);
		CompoundTag kept = back.getPersistentData().getCompoundOrEmpty(ServerPlayer.PERSISTED_NBT_TAG);
		helper.assertValueEqual(kept.getIntOr("shrinkbeyond:trophies", 0), 3, "trophies after dying");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, environment = "quiet")
	public static void specksOnDifferentMaterialsStillLandTogether(GameTestHelper helper) {
		helper.setBlock(new BlockPos(2, 1, 2), Blocks.STONE);
		helper.setBlock(new BlockPos(3, 1, 2), Blocks.OAK_PLANKS);
		ServerPlayer first = Testing.ready(helper.makeMockServerPlayerInLevel());
		ServerPlayer second = Testing.ready(helper.makeMockServerPlayerInLevel());
		try {
			ServerPlayer[] both = {first, second};
			for (int i = 0; i < 2; i++) {
				Vec3 at = helper.absoluteVec(new Vec3(2.98 + i * 0.04, 2.0, 2.5));
				TinySize.setScale(both[i], TinySize.SPECK_SCALE);
				both[i].refreshDimensions();
				both[i].snapTo(at.x, at.y, at.z);
			}
			Journey.smaller(first);
			Journey.smaller(second);
			helper.assertTrue(Depth.of(first.level()) == Depth.GAP && Depth.of(second.level()) == Depth.GAP, "not both in the gap");
			double apart = first.position().subtract(second.position()).horizontalDistance();
			// Where the two materials happen to lie side by side down there, they land a pixel apart by themselves.
			helper.assertTrue(apart < 64.0, "landed " + apart + " apart");
		} finally {
			for (ServerPlayer player : new ServerPlayer[] {first, second}) {
				Journey.onArrived(player);
				helper.getLevel().getServer().getPlayerList().remove(player);
			}
		}
		helper.succeed();
	}
}
