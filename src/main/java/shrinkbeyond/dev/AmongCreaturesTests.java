package shrinkbeyond.dev;

import static shrinkbeyond.dev.Testing.EMPTY;
import static shrinkbeyond.dev.Testing.pixel;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.feline.Ocelot;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SculkSensorBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gameevent.vibrations.VibrationSystem;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.car.ToyCar;
import shrinkbeyond.car.ToyCars;
import shrinkbeyond.circuit.Hidden;
import shrinkbeyond.interact.Webs;
import shrinkbeyond.little.LittleBoat;
import shrinkbeyond.little.LittleCart;
import shrinkbeyond.little.Littles;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinySize;

/** What creatures and the things around them make of a tiny player. */
@GameTestNamespace(ShrinkBeyond.ID)
public class AmongCreaturesTests {
	/** The air above the floor. */
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	private static final int HELMET_SLOT = 5;

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static ServerPlayer tiny(GameTestHelper helper, double x, double y, double z) {
		return Testing.tiny(helper, pixel(BLOCK, x, y, z), Items.AIR);
	}

	/** A pixel counted from the corner of the block above the floor. */
	private static BlockPos at(GameTestHelper helper, int x, int y, int z) {
		BlockPos origin = helper.absolutePos(BLOCK);
		return new BlockPos(origin.getX() * 16 + x, origin.getY() * 16 + y, origin.getZ() * 16 + z);
	}

	private static void build(GameTestHelper helper, int x, int y, int z, BlockState state) {
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		pixels.set(at(helper, x, y, z), Pixel.built(state));
		pixels.updateNeighbours();
		helper.assertTrue(pixels.write(), "could not build");
	}

	private static BlockState read(GameTestHelper helper, int x, int y, int z) {
		return new PixelLevel(helper.getLevel()).pixel(at(helper, x, y, z)).state();
	}

	// Piglins

	@GameTest(structure = EMPTY, environment = "piglins", maxTicks = 200)
	public static void piglinsMindTinyGoldDiggers(GameTestHelper helper) {
		floor(helper);
		Piglin piglin = helper.spawn(EntityTypes.PIGLIN, new BlockPos(1, 2, 2));
		piglin.setImmuneToZombification(true);
		piglin.setNoAi(true);
		ServerPlayer player = tiny(helper, 8, 16, 8);
		helper.startSequence().thenIdle(5)
			.thenExecute(() -> {
				helper.setBlock(BLOCK, Blocks.STONE);
				PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(8, 15, 8), 1));
				helper.assertFalse(piglin.getBrain().hasMemoryValue(MemoryModuleType.ANGRY_AT), "stone is nobody's business");
			})
			.thenIdle(60)
			.thenExecute(() -> {
				helper.setBlock(BLOCK, Blocks.GOLD_BLOCK);
				// Someone else, or the server takes this for digging too fast.
				PixelActions.dig(tiny(helper, 8, 16, 8), new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(7, 15, 8), 1));
				helper.assertTrue(read(helper, 7, 15, 8).isAir(), "not dug");
				helper.assertTrue(piglin.getBrain().hasMemoryValue(MemoryModuleType.ANGRY_AT), "digging gold should anger");
				piglin.discard();
			})
			.thenSucceed();
	}

	// Ocelots

	@GameTest(structure = EMPTY, environment = "ocelot", maxTicks = 600)
	public static void aWildOcelotPouncesOnTheTiny(GameTestHelper helper) {
		pounce(helper, false);
	}

	@GameTest(structure = EMPTY, environment = "trustingocelot", maxTicks = 600)
	public static void aTrustingOcelotLeavesTheTinyBe(GameTestHelper helper) {
		pounce(helper, true);
	}

	private static void pounce(GameTestHelper helper, boolean trusting) {
		floor(helper);
		Ocelot ocelot = helper.spawn(EntityTypes.OCELOT, new BlockPos(0, 2, 0));
		CompoundTag tag = Testing.saved(ocelot);
		tag.putBoolean("Trusting", trusting);
		ocelot.load(Testing.read(helper, tag));
		ServerPlayer player = Testing.tiny(helper, new Vec3(3.5, 2, 3.5), Items.AIR);
		helper.getLevel().addNewPlayer(player);
		for (int tick = 0; tick < 80; tick++) {
			player.tick();
		}
		Runnable leave = () -> {
			helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
			ocelot.discard();
		};
		if (trusting) {
			helper.startSequence()
				.thenExecuteFor(200, () -> helper.assertValueEqual(player.getHealth(), 20.0F, "health beside a trusting ocelot"))
				.thenExecute(leave)
				.thenSucceed();
		} else {
			helper.startSequence()
				.thenWaitUntil(() -> helper.assertTrue(player.getHealth() < 20.0F, "it should get them"))
				.thenExecute(() -> helper.assertValueEqual(player.getHealth(), 18.0F, "health after one swipe"))
				.thenExecute(leave)
				.thenSucceed();
		}
	}

	// Cobwebs

	@GameTest(structure = EMPTY)
	public static void weavingGetsTheTinyThroughWebs(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.COBWEB);
		for (boolean weaving : new boolean[] {false, true}) {
			ServerPlayer player = tiny(helper, 8, 4, 8);
			if (weaving) {
				player.addEffect(new MobEffectInstance(MobEffects.WEAVING, 200));
			}
			helper.assertValueEqual(Webs.isStuck(player), !weaving, "stuck with weaving " + weaving);
			Blocks.COBWEB.defaultBlockState().entityInside(helper.getLevel(), helper.absolutePos(BLOCK), player, InsideBlockEffectApplier.NOOP, true);
			double before = player.getX();
			player.move(MoverType.SELF, new Vec3(0.02, 0.0, 0.0));
			double moved = player.getX() - before;
			helper.assertTrue(Math.abs(moved - (weaving ? 0.01 : 0.0)) < 1.0E-6, "moved " + moved + " with weaving " + weaving);
		}
		helper.succeed();
	}

	// Pumpkins and heads

	@GameTest(structure = EMPTY)
	public static void onlyTinyPumpkinsAndHeadsFitTheTiny(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = tiny(helper, 8, 0, 8);
		player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
		player.doTick();
		helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "still wearing the big pumpkin");
		for (ItemStack big : new ItemStack[] {new ItemStack(Items.CARVED_PUMPKIN), new ItemStack(Items.ZOMBIE_HEAD)}) {
			player.inventoryMenu.setCarried(big);
			player.inventoryMenu.clicked(HELMET_SLOT, 0, ContainerInput.PICKUP, player);
			helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "put on " + big);
		}
		player.inventoryMenu.setCarried(TinyItem.shrink(new ItemStack(Items.CARVED_PUMPKIN)));
		player.inventoryMenu.clicked(HELMET_SLOT, 0, ContainerInput.PICKUP, player);
		helper.assertTrue(TinyItem.isTiny(player.getItemBySlot(EquipmentSlot.HEAD)), "the tiny pumpkin does not go on");
		player.doTick();
		helper.assertTrue(TinyItem.isTiny(player.getItemBySlot(EquipmentSlot.HEAD)), "the tiny pumpkin came off");
		Enderman enderman = EntityTypes.ENDERMAN.create(helper.getLevel(), EntitySpawnReason.COMMAND);
		helper.assertFalse(ForgeHooks.isNotDisguised(enderman).test(player), "endermen see through it");

		Skeleton skeleton = EntityTypes.SKELETON.create(helper.getLevel(), EntitySpawnReason.COMMAND);
		player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
		double bare = player.getVisibilityPercent(helper.getLevel(), skeleton);
		player.setItemSlot(EquipmentSlot.HEAD, TinyItem.shrink(new ItemStack(Items.SKELETON_SKULL)));
		helper.assertTrue(Math.abs(player.getVisibilityPercent(helper.getLevel(), skeleton) - bare / 2.0) < 1.0E-9, "a skull should halve what a skeleton sees");
		ServerPlayer big = Testing.survivor(helper, new Vec3(1.5, 2.0, 1.5), Items.AIR);
		big.setItemSlot(EquipmentSlot.HEAD, TinyItem.shrink(new ItemStack(Items.SKELETON_SKULL)));
		helper.assertValueEqual(big.getVisibilityPercent(helper.getLevel(), skeleton), 1.0, "a tiny skull on someone big");
		helper.succeed();
	}

	// Sculk

	@GameTest(structure = EMPTY)
	public static void nothingHearsTinyFootsteps(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.SCULK_SENSOR);
		SculkSensorBlockEntity sensor = (SculkSensorBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(BLOCK));
		Warden warden = EntityTypes.WARDEN.create(helper.getLevel(), EntitySpawnReason.COMMAND);
		ServerPlayer small = tiny(helper, 40, 0, 8);
		ServerPlayer big = Testing.survivor(helper, new Vec3(4.5, 2.0, 2.5), Items.AIR);
		Chicken chick = EntityTypes.CHICKEN.create(helper.getLevel(), EntitySpawnReason.COMMAND);
		TinyAnimals.shrink(chick);
		for (var user : new VibrationSystem.User[] {sensor.getVibrationUser(), warden.getVibrationUser()}) {
			for (var event : List.of(GameEvent.STEP, GameEvent.HIT_GROUND, GameEvent.SWIM)) {
				helper.assertFalse(user.isValidVibration(event, GameEvent.Context.of(small)), "heard a tiny " + event);
				helper.assertFalse(user.isValidVibration(event, GameEvent.Context.of(chick)), "heard a tiny chicken");
				helper.assertTrue(user.isValidVibration(event, GameEvent.Context.of(big)), "deaf to a big " + event);
			}
			helper.assertTrue(user.isValidVibration(GameEvent.BLOCK_DESTROY, GameEvent.Context.of(small)), "deaf to tiny digging");
		}
		helper.succeed();
	}

	// Farmland

	@GameTest(structure = EMPTY)
	public static void onlyLittleFarmlandGivesWayUnderTinyFeet(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(new BlockPos(1, 1, 1), Blocks.FARMLAND);
		build(helper, 8, 0, 8, Blocks.FARMLAND.defaultBlockState());
		ServerPlayer big = Testing.tiny(helper, new Vec3(1.5, 1.9375, 1.5), Items.AIR);
		BlockPos farm = helper.absolutePos(new BlockPos(1, 1, 1));
		for (int i = 0; i < 20; i++) {
			Blocks.FARMLAND.fallOn(helper.getLevel(), helper.getLevel().getBlockState(farm), farm, big, 3.0F);
		}
		helper.assertBlockPresent(Blocks.FARMLAND, new BlockPos(1, 1, 1));

		BlockPos block = helper.absolutePos(BLOCK);
		ServerPlayer player = tiny(helper, 8.5, 0.9375, 8.5);
		helper.getLevel().addNewPlayer(player);
		// Setting a foot down is no jump.
		for (int i = 0; i < 20; i++) {
			helper.getLevel().getBlockState(block).getBlock().fallOn(helper.getLevel(), helper.getLevel().getBlockState(block), block, player, 0.4F / 16);
		}
		helper.assertTrue(read(helper, 8, 0, 8).is(Blocks.FARMLAND), "trampled by a step");
		for (int i = 0; i < 40 && read(helper, 8, 0, 8).is(Blocks.FARMLAND); i++) {
			helper.getLevel().getBlockState(block).getBlock().fallOn(helper.getLevel(), helper.getLevel().getBlockState(block), block, player, 1.25F / 16);
		}
		helper.assertTrue(read(helper, 8, 0, 8).is(Blocks.DIRT), "jumping on little farmland should trample it, not " + read(helper, 8, 0, 8));
		helper.assertTrue(player.getY() >= block.getY() + 1.0 / 16 - 1.0E-6, "stuck in the dirt at " + (player.getY() - block.getY()) * 16);
		helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
		helper.succeed();
	}

	// Frost Walker

	private static ItemStack frostBoots(GameTestHelper helper) {
		ItemStack boots = new ItemStack(Items.IRON_BOOTS);
		boots.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FROST_WALKER), 1);
		return TinyItem.shrink(boots);
	}

	/** A few ticks for the game to find the ground under them. */
	private static void settle(ServerPlayer player) {
		for (int tick = 0; tick < 3; tick++) {
			player.doTick();
		}
	}

	@GameTest(structure = EMPTY, maxTicks = 900)
	public static void tinyFrostWalkerFreezesAtItsOwnSize(GameTestHelper helper) {
		floor(helper);
		// Two big pools in the floor, a block apart.
		for (int x : new int[] {1, 3}) {
			helper.setBlock(new BlockPos(x, 0, 1), Blocks.STONE);
			helper.setBlock(new BlockPos(x, 1, 1), Blocks.WATER);
		}
		// Light to melt by.
		helper.setBlock(new BlockPos(2, 3, 2), Blocks.GLOWSTONE);
		for (int x = 0; x < 16; x++) {
			build(helper, x, 0, 8, Blocks.STONE.defaultBlockState());
		}
		build(helper, 14, 0, 8, Blocks.WATER.defaultBlockState());
		build(helper, 9, 0, 8, Blocks.WATER.defaultBlockState());
		// Standing on the water's level, a pixel up on a stone.
		ServerPlayer player = tiny(helper, 7.5, 1, 8.5);
		player.setItemSlot(EquipmentSlot.FEET, frostBoots(helper));
		player.setOnGround(true);
		// The game's own disc of ice, which would reach both pools.
		EnchantmentHelper.runLocationChangedEffects(helper.getLevel(), player);
		helper.assertBlockPresent(Blocks.WATER, new BlockPos(1, 1, 1));
		helper.assertBlockPresent(Blocks.WATER, new BlockPos(3, 1, 1));
		settle(player);
		helper.assertTrue(read(helper, 9, 0, 8).is(Blocks.FROSTED_ICE), "the drop ahead should freeze, not " + read(helper, 9, 0, 8));
		helper.assertTrue(read(helper, 14, 0, 8).is(Blocks.WATER), "too far to freeze, " + read(helper, 14, 0, 8));
		helper.assertBlockPresent(Blocks.WATER, new BlockPos(3, 1, 1));

		// At the edge of the big block the big water next door is within reach.
		ServerPlayer edge = Testing.tiny(helper, new Vec3(3.0 - 2.0 / 16, 2.0, 1.5), Items.AIR);
		edge.setItemSlot(EquipmentSlot.FEET, frostBoots(helper));
		settle(edge);
		helper.assertBlockPresent(Blocks.FROSTED_ICE, new BlockPos(3, 1, 1));
		helper.assertBlockPresent(Blocks.WATER, new BlockPos(1, 1, 1));
		helper.succeedWhen(() -> helper.assertTrue(read(helper, 9, 0, 8).is(Blocks.WATER), "little frosted ice should melt, " + read(helper, 9, 0, 8)));
	}

	/** Next to something the hidden world runs, a lone frozen drop lasts as long as anywhere else. */
	@GameTest(structure = EMPTY, maxTicks = 900)
	public static void aFrozenDropByALittleMachineLasts(GameTestHelper helper) {
		floor(helper);
		for (int x = 0; x < 16; x++) {
			build(helper, x, 0, 8, Blocks.STONE.defaultBlockState());
		}
		build(helper, 9, 0, 8, Blocks.WATER.defaultBlockState());
		build(helper, 9, 0, 4, Blocks.REDSTONE_LAMP.defaultBlockState());
		build(helper, 10, 0, 4, Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.WALL).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
		ServerPlayer player = tiny(helper, 7.5, 1, 8.5);
		player.setItemSlot(EquipmentSlot.FEET, frostBoots(helper));
		player.setOnGround(true);
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				settle(player);
				helper.assertTrue(read(helper, 9, 0, 8).is(Blocks.FROSTED_ICE), "the drop ahead should freeze, not " + read(helper, 9, 0, 8));
				Testing.move(helper, player, new Vec3(2.5, 3.0, 4.5));
			})
			.thenIdle(5)
			.thenExecute(() -> {
				// However bright it is where the machine runs.
				ServerLevel hidden = helper.getLevel().getServer().getLevel(Hidden.WORLD);
				BlockPos there = Hidden.of(helper.getLevel().dimension(), helper.absolutePos(BLOCK), PixelGrid.index(9, 0, 8));
				helper.assertTrue(hidden.getBlockState(there).is(Blocks.FROSTED_ICE), "not by a machine, but " + hidden.getBlockState(there));
				for (int i = 0; i < 20; i++) {
					hidden.getBlockState(there).tick(hidden, there, hidden.getRandom());
				}
			})
			.thenExecuteFor(40, () -> helper.assertTrue(read(helper, 9, 0, 8).is(Blocks.FROSTED_ICE), "melted at once, " + read(helper, 9, 0, 8)))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY)
	public static void tinyFrostWalkerLeavesWaterOnClaimedLand(GameTestHelper helper) {
		floor(helper);
		for (int x = 6; x < 9; x++) {
			build(helper, x, 0, 8, Blocks.STONE.defaultBlockState());
		}
		build(helper, 9, 0, 8, Blocks.WATER.defaultBlockState());
		GiantDigTests.claim(helper, BLOCK, BLOCK);
		ServerPlayer player = tiny(helper, 7.5, 1, 8.5);
		player.setItemSlot(EquipmentSlot.FEET, frostBoots(helper));
		player.setOnGround(true);
		settle(player);
		helper.assertTrue(read(helper, 9, 0, 8).is(Blocks.WATER), "froze on somebody else's land");
		helper.succeed();
	}

	// Riding

	private static Chicken chick(GameTestHelper helper, Vec3 at) {
		Chicken chick = helper.spawnWithNoFreeWill(EntityTypes.CHICKEN, at);
		TinyAnimals.shrink(chick);
		return chick;
	}

	@GameTest(structure = EMPTY)
	public static void tinyAnimalsGetIntoLittleBoats(GameTestHelper helper) {
		floor(helper);
		LittleBoat boat = Littles.BOAT.get().create(helper.getLevel(), EntitySpawnReason.COMMAND);
		boat.setPos(helper.absoluteVec(new Vec3(2.5, 2.0, 2.5)));
		helper.getLevel().addFreshEntity(boat);
		Chicken big = helper.spawnWithNoFreeWill(EntityTypes.CHICKEN, new Vec3(4.5, 2.0, 4.5));
		helper.assertFalse(big.startRiding(boat), "a big chicken fits");
		Chicken chick = chick(helper, new Vec3(2.5, 2.0, 2.5));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(chick.getVehicle() == boat, "it should climb in"))
			.thenExecuteFor(20, () -> helper.assertTrue(chick.getVehicle() == boat, "and stay in"))
			.thenExecute(() -> {
				boat.discard();
				chick.discard();
				big.discard();
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY)
	public static void aRollingLittleCartScoopsUpTinyAnimals(GameTestHelper helper) {
		floor(helper);
		LittleCart cart = Littles.CART.get().create(helper.getLevel(), EntitySpawnReason.COMMAND);
		cart.setPos(helper.absoluteVec(new Vec3(2.5, 2.0, 2.5)));
		Chicken chick = chick(helper, new Vec3(2.5, 2.0, 2.5));
		cart.tick();
		helper.assertFalse(chick.isPassenger(), "a standing cart takes nobody");
		cart.setDeltaMovement(0.02, 0.0, 0.0);
		cart.tick();
		helper.assertTrue(chick.getVehicle() == cart, "a rolling one does");
		cart.tick();
		helper.assertTrue(chick.getVehicle() == cart, "and keeps them");
		chick.discard();
		cart.discard();
		helper.succeed();
	}

	// The toy car

	@GameTest(structure = EMPTY)
	public static void theToyCarAndItsGloveCompartment(GameTestHelper helper) {
		floor(helper);
		ToyCar car = ToyCars.TYPE.get().create(helper.getLevel(), EntitySpawnReason.COMMAND);
		car.setPos(helper.absoluteVec(new Vec3(2.5, 2.0, 2.5)));
		helper.getLevel().addFreshEntity(car);
		ServerPlayer driver = Testing.tiny(helper, new Vec3(2.5, 2.0, 2.4), Items.AIR);
		ServerPlayer friend = Testing.survivor(helper, new Vec3(2.5, 2.0, 1.5), Items.AIR);

		driver.setShiftKeyDown(true);
		car.interact(driver, InteractionHand.MAIN_HAND, Vec3.ZERO);
		driver.setShiftKeyDown(false);
		helper.assertTrue(driver.containerMenu != driver.inventoryMenu && driver.containerMenu.stillValid(driver), "the glove compartment should open");
		TinySize.setScale(driver, 1.0);
		helper.assertFalse(driver.containerMenu.stillValid(driver), "open to someone big");
		TinySize.setScale(driver, TinySize.TINY_SCALE);
		driver.setPos(driver.position().add(2.0, 0.0, 0.0));
		helper.assertFalse(driver.containerMenu.stillValid(driver), "open from far away");
		driver.setPos(driver.position().add(-2.0, 0.0, 0.0));

		car.interact(driver, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(driver.getVehicle() == car, "not driving");
		car.hurt(helper.getLevel().damageSources().playerAttack(friend), 1.0F);
		helper.assertTrue(car.isAlive() && driver.getVehicle() == car, "hit out from under the driver");
		TinySize.setScale(driver, TinySize.SPECK_SCALE);
		car.tick();
		helper.assertFalse(driver.isPassenger(), "a speck stays at the wheel");
		car.hurt(helper.getLevel().damageSources().thrown(car, friend), 0.0F);
		helper.assertTrue(car.isAlive(), "a snowball broke it");

		car.interact(friend, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(car.isRemoved(), "an empty car should be picked up");
		helper.assertFalse(driver.containerMenu.stillValid(driver), "still open without a car");
		helper.succeed();
	}

	private static ToyCar car(GameTestHelper helper, Vec3 at) {
		ToyCar car = ToyCars.TYPE.get().create(helper.getLevel(), EntitySpawnReason.COMMAND);
		car.setPos(helper.absoluteVec(at));
		helper.getLevel().addFreshEntity(car);
		return car;
	}

	@GameTest(structure = EMPTY)
	public static void twoFitInTheToyCar(GameTestHelper helper) {
		floor(helper);
		ToyCar car = car(helper, new Vec3(2.5, 2.0, 2.5));
		ServerPlayer driver = Testing.tiny(helper, new Vec3(2.5, 2.0, 2.4), Items.AIR);
		ServerPlayer friend = Testing.tiny(helper, new Vec3(2.5, 2.0, 2.4), Items.AIR);
		ServerPlayer third = Testing.tiny(helper, new Vec3(2.5, 2.0, 2.4), Items.AIR);
		for (ServerPlayer player : List.of(driver, friend, third)) {
			car.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
		}
		helper.assertTrue(driver.getVehicle() == car && friend.getVehicle() == car, "two should fit in");
		helper.assertFalse(third.isPassenger(), "and no more than that");
		helper.assertTrue(car.getControllingPassenger() == driver, "the first one drives");
		car.positionRider(driver);
		car.positionRider(friend);
		helper.assertTrue(driver.position().distanceTo(friend.position()) > 0.06, "they sit in each other");
		driver.stopRiding();
		helper.assertTrue(car.getControllingPassenger() == friend, "then the other one can drive");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void theToyCarIsCarriedWithWhoeverIsInIt(GameTestHelper helper) {
		floor(helper);
		ToyCar car = car(helper, new Vec3(2.5, 2.0, 2.5));
		ServerPlayer driver = Testing.tiny(helper, new Vec3(2.5, 2.0, 2.4), Items.AIR);
		ServerPlayer friend = Testing.tiny(helper, new Vec3(2.5, 2.0, 2.4), Items.AIR);
		ServerPlayer carrier = Testing.survivor(helper, new Vec3(2.5, 2.0, 1.5), Items.AIR);
		car.interact(driver, InteractionHand.MAIN_HAND, Vec3.ZERO);
		car.interact(friend, InteractionHand.MAIN_HAND, Vec3.ZERO);

		// Aiming at somebody in it does the same as aiming at the car.
		carrier.interactOn(driver, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(car.getVehicle() == carrier && driver.getVehicle() == car && friend.getVehicle() == car, "all of them should be up there");
		helper.assertTrue(car.getControllingPassenger() == null, "nobody drives on a shoulder");
		helper.assertTrue(car.shouldBeSaved(), "gone after a crash");
		carrier.positionRider(car);
		car.positionRider(driver);
		double up = driver.getY() - carrier.getY();
		helper.assertTrue(up > 1.35 && up < 1.6, up + " up");

		// Back on the ground, where they were told to go.
		BlockPos ground = new BlockPos(3, 1, 3);
		carrier.setShiftKeyDown(true);
		Testing.rightClick(carrier, Testing.hit(helper, ground, Direction.UP, 8, 16, 8));
		helper.assertFalse(car.isPassenger(), "still carried");
		helper.assertTrue(driver.getVehicle() == car && friend.getVehicle() == car, "fell out on the way");
		helper.assertTrue(car.position().distanceTo(helper.absoluteVec(new Vec3(3.5, 2.0, 3.5))) < 1.0E-3, "set down somewhere else");
		helper.assertTrue(car.getControllingPassenger() == driver, "the driver can drive again");
		carrier.setShiftKeyDown(false);

		// Someone who leaves the game must not take the one who carries them along.
		carrier.interactOn(car, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(car.getVehicle() == carrier, "picked up again");
		PlayerEvent.PlayerLoggedOutEvent.BUS.post(new PlayerEvent.PlayerLoggedOutEvent(driver));
		helper.assertTrue(driver.getRootVehicle() == car && car.getY() - carrier.getY() < 0.1, "the car should be on the ground then");

		// And who hops out up there falls, until only an empty car is left to take.
		carrier.interactOn(car, InteractionHand.MAIN_HAND, Vec3.ZERO);
		for (ServerPlayer rider : List.of(driver, friend)) {
			carrier.positionRider(car);
			car.positionRider(rider);
			rider.setShiftKeyDown(true);
			rider.rideTick();
			helper.assertTrue(!rider.isPassenger() && rider.getY() - carrier.getY() > 1.0, "not falling from the shoulder");
		}
		car.tick();
		helper.assertTrue(car.isRemoved() && carrier.getInventory().hasAnyMatching(stack -> stack.is(ToyCars.ITEM.get())), "the empty car is kept");
		helper.succeed();
	}
}
