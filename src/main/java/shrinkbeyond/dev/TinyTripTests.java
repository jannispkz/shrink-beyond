package shrinkbeyond.dev;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.monster.Strider;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.entity.vehicle.minecart.Minecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.depth.Hips;
import shrinkbeyond.depth.Journey;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** Tiny players getting about: riding, carts, chorus fruit, portals and the ways back up. */
@GameTestNamespace(ShrinkBeyond.ID)
public class TinyTripTests {
	private static final String EMPTY = Testing.EMPTY;
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static ServerPlayer small(GameTestHelper helper, Vec3 at) {
		return Testing.tiny(helper, at, Items.AIR);
	}

	private static ServerPlayer big(GameTestHelper helper, Vec3 at) {
		return Testing.survivor(helper, at, Items.AIR);
	}

	/** Holds right click long enough to eat what is in the hand. */
	private static void eat(ServerPlayer player, ItemStack food) {
		player.setItemInHand(InteractionHand.MAIN_HAND, food);
		player.getCooldowns().removeCooldown(player.getCooldowns().getCooldownGroup(food));
		player.gameMode.useItem(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
		for (int tick = 0; tick < 40; tick++) {
			player.doTick();
		}
	}

	private static void getsOn(GameTestHelper helper, ServerPlayer player, Entity vehicle) {
		player.interactOn(vehicle, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(player.getVehicle() == vehicle, "cannot get onto " + vehicle.getType());
	}

	// Riding

	@GameTest(structure = EMPTY)
	public static void theTinyRideAlongButDoNotSteer(GameTestHelper helper) {
		floor(helper);
		Boat boat = helper.spawn(EntityTypes.OAK_BOAT, BLOCK);
		Horse horse = helper.spawnWithNoFreeWill(EntityTypes.HORSE, BLOCK);
		horse.setTamed(true);
		horse.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
		Camel camel = helper.spawnWithNoFreeWill(EntityTypes.CAMEL, BLOCK);
		camel.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
		Pig pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, BLOCK);
		pig.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
		Strider strider = helper.spawnWithNoFreeWill(EntityTypes.STRIDER, BLOCK);
		strider.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));

		for (Entity vehicle : new Entity[] {boat, horse, camel, pig, strider}) {
			ServerPlayer rider = small(helper, new Vec3(2.5, 2.0, 2.5));
			ServerPlayer driver = big(helper, new Vec3(2.5, 2.0, 2.5));
			if (vehicle == pig || vehicle == strider) {
				ItemStack stick = new ItemStack(vehicle == pig ? Items.CARROT_ON_A_STICK : Items.WARPED_FUNGUS_ON_A_STICK);
				rider.setItemInHand(InteractionHand.OFF_HAND, TinyItem.shrink(stick.copy()));
				driver.setItemInHand(InteractionHand.OFF_HAND, stick);
			}
			getsOn(helper, rider, vehicle);
			helper.assertTrue(vehicle.getControllingPassenger() == null && rider.getControlledVehicle() == null, "steers the " + vehicle.getType());
			rider.stopRiding();
			getsOn(helper, driver, vehicle);
			helper.assertTrue(vehicle.getControllingPassenger() == driver, "someone big cannot steer the " + vehicle.getType());
			driver.stopRiding();
			if (vehicle instanceof Mob mob) {
				mob.discard();
			}
		}

		// A friend further back takes the oars.
		ServerPlayer rider = small(helper, new Vec3(2.5, 2.0, 2.5));
		ServerPlayer friend = big(helper, new Vec3(2.5, 2.0, 2.5));
		getsOn(helper, rider, boat);
		getsOn(helper, friend, boat);
		helper.assertTrue(boat.getControllingPassenger() == friend, "the friend should row");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void theTinySitWhereTheyCanSeeOut(GameTestHelper helper) {
		floor(helper);
		Boat boat = helper.spawn(EntityTypes.OAK_BOAT, BLOCK);
		Minecart cart = helper.spawn(EntityTypes.MINECART, BLOCK);
		for (Entity vehicle : new Entity[] {boat, cart}) {
			ServerPlayer rider = small(helper, new Vec3(2.5, 2.0, 2.5));
			getsOn(helper, rider, vehicle);
			vehicle.positionRider(rider);
			// The edge of either is more than half a block up.
			helper.assertTrue(rider.getEyeY() > vehicle.getY() + 0.6, "lost at the bottom of the " + vehicle.getType() + ": " + (rider.getEyeY() - vehicle.getY()));
			helper.assertTrue(rider.position().subtract(vehicle.position()).horizontalDistance() > 0.45, "on its edge");
			rider.stopRiding();
			ServerPlayer driver = big(helper, new Vec3(2.5, 2.0, 2.5));
			getsOn(helper, driver, vehicle);
			vehicle.positionRider(driver);
			helper.assertTrue(driver.getY() < vehicle.getY(), "someone big sits as before");
			driver.stopRiding();
		}
		helper.succeed();
	}

	private static Minecart cartOnRails(GameTestHelper helper) {
		floor(helper);
		for (int x = 0; x < 5; x++) {
			helper.setBlock(new BlockPos(x, 2, 2), Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, RailShape.EAST_WEST));
		}
		return helper.spawn(EntityTypes.MINECART, new BlockPos(1, 2, 2));
	}

	@GameTest(structure = EMPTY)
	public static void theTinyDoNotDriveCarts(GameTestHelper helper) {
		Minecart cart = cartOnRails(helper);
		double[] gone = new double[2];
		for (int i = 0; i < 2; i++) {
			ServerPlayer rider = i == 0 ? big(helper, new Vec3(1.5, 2.0, 2.5)) : small(helper, new Vec3(1.5, 2.0, 2.5));
			cart.snapTo(helper.absoluteVec(new Vec3(1.5, 2.0625, 2.5)));
			cart.setDeltaMovement(Vec3.ZERO);
			getsOn(helper, rider, cart);
			double from = cart.getX();
			for (int tick = 0; tick < 5; tick++) {
				// They hold down the key for walking on, and look along the track.
				rider.setYRot(-90.0F);
				rider.setLastClientInput(new Input(true, false, false, false, false, false, false));
				cart.tick();
			}
			gone[i] = cart.getX() - from;
			rider.stopRiding();
		}
		helper.assertTrue(gone[0] > 0.002, "someone big should get it going, went " + gone[0]);
		helper.assertTrue(Math.abs(gone[1]) < 1.0E-6, "someone tiny got it going " + gone[1]);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void theTinyBarelyPushCarts(GameTestHelper helper) {
		Minecart cart = cartOnRails(helper);
		ServerPlayer large = big(helper, new Vec3(1.1, 2.0, 2.5));
		ServerPlayer little = small(helper, new Vec3(1.1, 2.0, 2.5));
		cart.setDeltaMovement(Vec3.ZERO);
		cart.push(large);
		double theirs = cart.getDeltaMovement().x;
		cart.setDeltaMovement(Vec3.ZERO);
		cart.push(little);
		double mine = cart.getDeltaMovement().x;
		helper.assertTrue(theirs > 0.01, "someone big pushes it, " + theirs);
		helper.assertTrue(mine > 0.0 && mine < theirs / 200, "someone tiny pushes it " + mine + " against " + theirs);
		helper.succeed();
	}

	// Chorus fruit

	@GameTest(structure = EMPTY)
	public static void chorusFruitMovesTheTinyATinyWay(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = small(helper, new Vec3(2.5, 2.0, 2.5));
		double most = 0.0;
		for (int bite = 0; bite < 6; bite++) {
			Testing.move(helper, player, new Vec3(2.5, 2.0, 2.5));
			player.getFoodData().setFoodLevel(10);
			Vec3 from = player.position();
			eat(player, bite % 2 == 0 ? new ItemStack(Items.CHORUS_FRUIT) : TinyItem.shrink(new ItemStack(Items.CHORUS_FRUIT)));
			Vec3 way = player.position().subtract(from);
			helper.assertTrue(Math.abs(way.x) <= 0.51 && Math.abs(way.z) <= 0.51 && Math.abs(way.y) < 0.01, "went " + way);
			most = Math.max(most, way.horizontalDistance());
		}
		helper.assertTrue(most > 0.03, "never went anywhere");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aMushroomIsNotWastedOnSomeoneStillShrinking(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK.below(), Blocks.MYCELIUM);
		helper.setBlock(BLOCK, Blocks.BROWN_MUSHROOM);
		ServerPlayer player = small(helper, Testing.pixel(BLOCK, 8, 0, 2));
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		TinySize.shrink(player);
		helper.assertTrue(TinySize.isChanging(player), "not shrinking");
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 8, 3, 5));
		helper.assertBlockPresent(Blocks.BROWN_MUSHROOM, BLOCK);
		helper.succeed();
	}

	// Growing in a chest

	@GameTest(structure = EMPTY)
	public static void aChestOnlyBurstsWhenThereIsRoomToGrow(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.CHEST);
		helper.getBlockEntity(BLOCK, ChestBlockEntity.class).setItem(0, new ItemStack(Items.DIAMOND));
		for (BlockPos around : BlockPos.betweenClosed(BLOCK.offset(-1, 0, -1), BLOCK.offset(1, 2, 1))) {
			if (!around.equals(BLOCK)) {
				helper.setBlock(around, Blocks.BEDROCK);
			}
		}
		ServerPlayer player = small(helper, Testing.pixel(BLOCK, 8, 1, 8));
		eat(player, new ItemStack(Items.BROWN_MUSHROOM));
		helper.assertBlockPresent(Blocks.CHEST, BLOCK);
		helper.assertFalse(TinySize.isChanging(player), "grew with no room");
		helper.assertTrue(player.getInventory().countItem(Items.BROWN_MUSHROOM) == 1, "the mushroom should be given back");

		for (BlockPos above : BlockPos.betweenClosed(BLOCK.offset(-1, 1, -1), BLOCK.offset(1, 2, 1))) {
			helper.setBlock(above, Blocks.AIR);
		}
		eat(player, new ItemStack(Items.BROWN_MUSHROOM));
		helper.assertBlockPresent(Blocks.AIR, BLOCK);
		helper.succeed();
	}

	// Portals

	private static void join(GameTestHelper helper, ServerPlayer... players) {
		for (ServerPlayer player : players) {
			helper.getLevel().addNewPlayer(player);
		}
	}

	private static void leave(ServerPlayer... players) {
		for (ServerPlayer player : players) {
			player.level().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
		}
	}

	private static void go(ServerPlayer player, ResourceKey<Level> to, Vec3 spot) {
		ServerLevel level = player.level().getServer().getLevel(to);
		player.teleport(new TeleportTransition(level, spot, Vec3.ZERO, 0.0F, 0.0F, TeleportTransition.DO_NOTHING));
	}

	@GameTest(structure = EMPTY)
	public static void aRiderGoesThroughPortalsToo(GameTestHelper helper) {
		floor(helper);
		ServerPlayer carrier = big(helper, new Vec3(2.5, 2.0, 2.5));
		ServerPlayer rider = small(helper, new Vec3(2.5, 2.0, 2.85));
		join(helper, carrier, rider);
		rider.interactOn(carrier, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(rider.getVehicle() == carrier, "not up there");
		// The very thing a portal does with whoever steps into it.
		go(carrier, Level.NETHER, new Vec3(1000.5, 100.0, 1000.5));
		helper.startSequence().thenWaitUntil(() -> {
			helper.assertTrue(rider.level().dimension() == Level.NETHER, "left behind in " + rider.level().dimension().identifier());
			helper.assertTrue(rider.getVehicle() == carrier, "off the shoulder");
		}).thenExecute(() -> leave(rider, carrier)).thenSucceed();
	}

	@GameTest(structure = EMPTY)
	public static void aRiderComesHomeFromTheEndToo(GameTestHelper helper) {
		floor(helper);
		ServerPlayer carrier = big(helper, new Vec3(2.5, 2.0, 2.5));
		ServerPlayer rider = small(helper, new Vec3(2.5, 2.0, 2.85));
		join(helper, carrier, rider);
		rider.interactOn(carrier, InteractionHand.MAIN_HAND, Vec3.ZERO);
		carrier.showEndCredits();
		helper.assertFalse(rider.isPassenger(), "the game drops them first");
		ServerPlayer[] home = new ServerPlayer[1];
		helper.startSequence().thenIdle(3).thenExecute(() ->
			home[0] = carrier.level().getServer().getPlayerList().respawn(carrier, true, Entity.RemovalReason.CHANGED_DIMENSION)
		).thenWaitUntil(() -> helper.assertTrue(rider.getVehicle() == home[0], "not brought along"))
			.thenExecute(() -> {
				leave(rider);
				home[0].level().getServer().getPlayerList().remove(home[0]);
			}).thenSucceed();
	}

	// The ways back up

	private static CompoundTag place(ServerLevel level, Vec3 spot) {
		CompoundTag saved = new CompoundTag();
		saved.putString("level", level.dimension().identifier().toString());
		saved.putDouble("x", spot.x);
		saved.putDouble("y", spot.y);
		saved.putDouble("z", spot.z);
		return saved;
	}

	/**
	 * The test server has none of the small worlds, so this takes the way back that someone gets who logs in after their
	 * small world is gone. It is the same one as coming back up.
	 */
	@GameTest(structure = EMPTY)
	public static void comingBackUpIntoAFilledSpot(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = small(helper, new Vec3(2.5, 2.0, 2.5));
		Vec3 left = player.position();
		CompoundTag spots = new CompoundTag();
		spots.put("real", place(helper.getLevel(), left));
		spots.put("CRUMBS", place(helper.getLevel(), left));
		player.getPersistentData().put("shrinkbeyond:way_back", spots);
		helper.setBlock(BLOCK, Blocks.STONE);

		ForgeEventFactory.firePlayerLoggedIn(player);
		Journey.onArrived(player);
		player.refreshDimensions();
		helper.assertTrue(TinySize.isSpeck(player), "should be back as a speck");
		helper.assertTrue(player.level().noCollision(player, player.getBoundingBox().deflate(1.0E-7)), "inside a block at " + player.position().subtract(left));
		double off = player.position().distanceTo(left);
		helper.assertTrue(off > 0.1 && off < 1.2, "should be just outside the block, not " + player.position().subtract(left));
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void theHipLeadsOutOfTheEnd(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = small(helper, new Vec3(2.5, 2.0, 2.5));
		Hips.press(player, false);
		helper.assertFalse(TinySize.isChanging(player), "here it takes a mushroom");
		go(player, Level.END, new Vec3(1000.5, 100.0, 1000.5));
		Hips.press(player, false);
		helper.assertTrue(TinySize.isChanging(player), "stuck in the End");
		leave(player);
		helper.succeed();
	}
}
