package shrinkbeyond.dev;

import net.minecraft.util.Prediction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.giant.GiantContent;
import shrinkbeyond.giant.GiantHand;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.giant.SkyBodies;
import shrinkbeyond.giant.Stomping;
import shrinkbeyond.size.TinyHop;
import shrinkbeyond.size.TinySize;

/** What befalls giants: effects, the big monsters, each other, their things, and the sun and moon. Not part of the finished mod. */
@GameTestNamespace(ShrinkBeyond.ID)
public class GiantFateTests {
	private static final String YARD = "shrinkbeyond:yard";
	private static final int GROUND = 3;
	private static final int MIDDLE = 12;

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 24; x++) {
			for (int z = 0; z < 24; z++) {
				helper.setBlock(new BlockPos(x, GROUND - 1, z), Blocks.GRASS_BLOCK);
			}
		}
	}

	private static ServerPlayer player(GameTestHelper helper, int x, int z, double scale) {
		ServerPlayer player = Testing.survivor(helper, new Vec3(x + 0.5, GROUND, z + 0.5), Items.AIR);
		if (scale > 1.0) {
			GiantSize.setScale(player, scale);
			player.refreshDimensions();
		}
		return player;
	}

	/** Past the moment after joining in which nothing can hurt them. */
	private static void settle(ServerPlayer player) {
		for (int i = 0; i < 61; i++) {
			player.tick();
		}
	}

	private static void assertEffect(GameTestHelper helper, ServerPlayer player, net.minecraft.core.Holder<MobEffect> effect, int atLeast, int amplifier) {
		MobEffectInstance has = player.getEffect(effect);
		helper.assertTrue(has != null && has.getDuration() >= atLeast && has.getAmplifier() == amplifier, effect.getRegisteredName() + " is " + has);
	}

	@GameTest(structure = YARD)
	public static void whatTheWorldKeepsUpWorksInFullOnGiants(GameTestHelper helper) {
		floor(helper);
		ServerPlayer giant = player(helper, MIDDLE, MIDDLE, GiantSize.COLOSSAL);
		// As a beacon and a conduit give them.
		giant.addEffect(new MobEffectInstance(MobEffects.SPEED, 340, 1, true, true));
		giant.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER, 260, 0, true, true));
		// As a warden and an elder guardian do.
		giant.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 260, 0, false, false));
		giant.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 6000, 2));
		assertEffect(helper, giant, MobEffects.SPEED, 340, 1);
		assertEffect(helper, giant, MobEffects.CONDUIT_POWER, 260, 0);
		assertEffect(helper, giant, MobEffects.DARKNESS, 260, 0);
		assertEffect(helper, giant, MobEffects.MINING_FATIGUE, 6000, 2);

		giant.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.TURTLE_HELMET));
		giant.doTick();
		assertEffect(helper, giant, MobEffects.WATER_BREATHING, 190, 0);

		// What comes out of a bottle stays weak.
		giant.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 3600, 1));
		helper.assertTrue(giant.getEffect(MobEffects.JUMP_BOOST).getDuration() < 100 && giant.getEffect(MobEffects.JUMP_BOOST).getAmplifier() == 0,
			"a potion on a giant: " + giant.getEffect(MobEffects.JUMP_BOOST));
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void aTotemSavesAGiantInFull(GameTestHelper helper) {
		floor(helper);
		ServerPlayer giant = player(helper, MIDDLE, MIDDLE, GiantSize.COLOSSAL);
		settle(giant);
		giant.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
		giant.hurt(giant.damageSources().magic(), 1000.0F);
		helper.assertTrue(giant.isAlive(), "the totem should have saved them");
		assertEffect(helper, giant, MobEffects.REGENERATION, 900, 1);
		assertEffect(helper, giant, MobEffects.ABSORPTION, 100, 1);
		assertEffect(helper, giant, MobEffects.FIRE_RESISTANCE, 800, 0);
		// And only the totem's own effects.
		giant.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 3600, 0));
		helper.assertTrue(giant.getEffect(MobEffects.JUMP_BOOST).getDuration() < 100, "a potion afterwards is weak again");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void aWardenAndAWitherReachTheBiggest(GameTestHelper helper) {
		floor(helper);
		ServerPlayer giant = player(helper, MIDDLE, MIDDLE, GiantSize.COLOSSAL);
		settle(giant);
		for (EntityType<? extends LivingEntity> boss : java.util.List.of(EntityTypes.WARDEN, EntityTypes.WITHER)) {
			LivingEntity attacker = boss.create(helper.getLevel(), EntitySpawnReason.COMMAND);
			giant.setHealth(20.0F);
			giant.damageCooldownTime = 0;
			giant.hurt(giant.damageSources().mobAttack(attacker), 30.0F);
			helper.assertTrue(giant.getHealth() < 18.0F && giant.getHealth() > 10.0F, boss.getDescriptionId() + " should hurt, and not too much: " + giant.getHealth());
		}
		giant.setHealth(20.0F);
		giant.damageCooldownTime = 0;
		giant.hurt(giant.damageSources().mobAttack(EntityTypes.ZOMBIE.create(helper.getLevel(), EntitySpawnReason.COMMAND)), 30.0F);
		helper.assertValueEqual(giant.getHealth(), 20.0F, "health after a zombie at their ankles");
		helper.succeed();
	}

	@GameTest(structure = YARD, environment = "stompedgiant")
	public static void theBiggestStompAndSweepSmallerGiants(GameTestHelper helper) {
		floor(helper);
		ServerPlayer giant = player(helper, 4, MIDDLE, GiantSize.COLOSSAL);
		// Nothing gets dug up, so the tests next door stay whole.
		giant.getAbilities().mayBuild = false;
		ServerPlayer friend = player(helper, MIDDLE + 6, MIDDLE, GiantSize.HUGE);
		ServerPlayer equal = player(helper, MIDDLE + 6, MIDDLE + 6, GiantSize.COLOSSAL);
		settle(friend);
		settle(equal);
		// Enough to live through all of it.
		friend.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000.0);
		friend.setHealth(1000.0F);
		helper.getLevel().addNewPlayer(friend);
		helper.getLevel().addNewPlayer(equal);
		// The test server starts with fighting between players off.
		boolean pvp = helper.getLevel().getGameRules().get(GameRules.PVP);
		Testing.pvp(helper.getLevel(), true);

		Stomping.land(giant, 40.0, true);
		float stomped = 1000.0F - friend.getHealth();
		float other = 20.0F - equal.getHealth();

		friend.setHealth(1000.0F);
		friend.damageCooldownTime = 0;
		Cow cow = helper.spawnWithNoFreeWill(EntityTypes.COW, new BlockPos(MIDDLE + 6, GROUND, MIDDLE + 3));
		GiantHand.sweep(giant, cow);
		float swept = 1000.0F - friend.getHealth();

		// With friends out of bounds, they are not thrown around either.
		Testing.pvp(helper.getLevel(), false);
		friend.setHealth(1000.0F);
		friend.damageCooldownTime = 0;
		friend.setDeltaMovement(Vec3.ZERO);
		Stomping.land(giant, 40.0, true);
		Vec3 thrown = friend.getDeltaMovement();
		Testing.pvp(helper.getLevel(), pvp);
		friend.discard();
		equal.discard();
		cow.discard();

		helper.assertTrue(stomped > 0.0F, "a giant a quarter the size gets stomped");
		helper.assertValueEqual(other, 0.0F, "harm to an equal");
		helper.assertTrue(swept > 0.0F, "and caught up in a punch");
		helper.assertValueEqual(thrown, Vec3.ZERO, "how a friend is thrown with fighting off");
		helper.succeed();
	}

	@GameTest(structure = YARD, maxTicks = 100)
	public static void parrotsDoNotSitOnTinyShoulders(GameTestHelper helper) {
		floor(helper);
		CompoundTag parrot = new CompoundTag();
		Parrot bird = EntityTypes.PARROT.create(helper.getLevel(), EntitySpawnReason.COMMAND);
		parrot.putString("id", "minecraft:parrot");
		parrot.merge(Testing.saved(bird));
		ServerPlayer little = Testing.tiny(helper, new Vec3(4.5, GROUND, 4.5), Items.AIR);
		helper.assertFalse(little.setEntityOnShoulder(parrot.copy()), "no parrot gets on someone tiny");
		ServerPlayer shrinking = player(helper, MIDDLE, MIDDLE, 1.0);
		helper.assertTrue(shrinking.setEntityOnShoulder(parrot.copy()), "one gets on someone normal");
		TinySize.setScale(shrinking, TinySize.TINY_SCALE);
		helper.runAfterDelay(25, () -> {
			shrinking.doTick();
			boolean off = shrinking.getShoulderEntityLeft().isEmpty();
			helper.getEntities(EntityTypes.PARROT).forEach(Parrot::discard);
			helper.assertTrue(off, "and hops off when they get small");
			helper.succeed();
		});
	}

	@GameTest(structure = YARD, maxTicks = 100)
	public static void aGiantTossesThingsClearOfTheirFeet(GameTestHelper helper) {
		floor(helper);
		ServerPlayer giant = player(helper, MIDDLE, 8, GiantSize.BIG);
		giant.setYRot(0.0F);
		giant.setXRot(0.0F);
		ItemEntity tossed = giant.drop(new ItemStack(Items.DIAMOND), false, Prediction.SERVER_ONLY);
		helper.assertTrue(tossed.getY() - giant.getY() < giant.getBbHeight() * 0.5, "it leaves from the hand, not the eyes");
		helper.runAfterDelay(40, () -> {
			boolean clear = !giant.getBoundingBox().inflate(1.0, 0.5, 1.0).intersects(tossed.getBoundingBox());
			Vec3 at = tossed.position();
			tossed.discard();
			helper.assertTrue(clear, "it should not be picked straight back up: " + at.subtract(giant.position()));

			giant.setHealth(0.0F);
			ItemEntity lost = giant.drop(new ItemStack(Items.DIAMOND), false, Prediction.SERVER_ONLY);
			helper.assertTrue(Math.abs(lost.getY() - giant.getY() - 1.32) < 0.01, "what a beaten giant had stays low: " + (lost.getY() - giant.getY()));
			helper.succeed();
		});
	}

	// A giant this size is taller than the lid the test area normally has.
	@GameTest(structure = YARD, environment = "gianthop", skyAccess = true)
	public static void aChorusHopIsNoFall(GameTestHelper helper) {
		floor(helper);
		ServerPlayer giant = player(helper, MIDDLE, MIDDLE, GiantSize.HUGE);
		Stomping.tick(giant);
		Testing.move(helper, giant, new Vec3(MIDDLE + 0.5, GROUND + 20, MIDDLE + 0.5));
		giant.setOnGround(false);
		Stomping.tick(giant);
		Vec3 below = helper.absoluteVec(new Vec3(MIDDLE + 1.5, GROUND + 2, MIDDLE + 0.5));
		boolean moved = TinyHop.teleport(giant, below.x, below.y, below.z, false);
		giant.setOnGround(true);
		Stomping.tick(giant);
		helper.assertTrue(moved, "the fruit should have taken them down");
		helper.assertBlockPresent(Blocks.GRASS_BLOCK, new BlockPos(MIDDLE + 1, GROUND - 1, MIDDLE));
		helper.succeed();
	}

	private static ItemStack take(ServerPlayer player, boolean sun) {
		for (int punch = 0; punch < 3; punch++) {
			SkyBodies.loosen(player, sun, player.position().add(0.0, 5.0, 0.0));
		}
		return player.getInventory().getNonEquipmentItems().stream()
			.filter(stack -> stack.is(sun ? GiantContent.SUN_ITEM.get() : GiantContent.MOON_ITEM.get()))
			.findFirst().orElse(ItemStack.EMPTY);
	}

	@GameTest(structure = YARD, environment = "sky")
	public static void theSunStaysOutOfChestsAndFrames(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, MIDDLE, MIDDLE, 1.0);
		ItemStack sun = take(player, true);
		helper.assertFalse(sun.isEmpty(), "the sun should have been taken");

		SimpleContainer inside = new SimpleContainer(27);
		ChestMenu chest = ChestMenu.threeRows(1, player.getInventory(), inside);
		helper.assertFalse(chest.getSlot(0).mayPlace(sun), "it does not go in a chest");
		int pocket = chest.slots.size() - 9 + player.getInventory().findSlotMatchingItem(sun);
		helper.assertTrue(chest.getSlot(pocket).getItem() == sun && chest.getSlot(pocket).mayPlace(sun), "it does stay in their pocket");
		chest.quickMoveStack(player, pocket);
		helper.assertTrue(inside.isEmpty(), "not by shift clicking either");
		helper.assertFalse(sun.getItem().canFitInsideContainerItems(), "nor in a shulker box or bundle");
		ItemEntity lying = new ItemEntity(helper.getLevel(), player.getX(), player.getY(), player.getZ(), sun.copy());
		helper.assertFalse(HopperBlockEntity.addItem(inside, lying), "a hopper leaves it lying");

		player.setItemInHand(InteractionHand.MAIN_HAND, sun);
		ItemFrame frame = new ItemFrame(helper.getLevel(), helper.absolutePos(new BlockPos(MIDDLE + 2, GROUND, MIDDLE)), Direction.UP);
		helper.getLevel().addFreshEntity(frame);
		player.interactOn(frame, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(frame.getItem().isEmpty(), "a frame does not take it");
		ArmorStand stand = helper.spawn(EntityTypes.ARMOR_STAND, new BlockPos(MIDDLE - 2, GROUND, MIDDLE));
		InteractionResult handed = player.interactOn(stand, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertValueEqual(handed, InteractionResult.FAIL, "handing it to an armour stand");
		frame.discard();
		stand.discard();

		SkyBodies.bringBack(helper.getLevel().getServer());
		helper.succeed();
	}

	@GameTest(structure = YARD, environment = "oldsky")
	public static void oldCopiesOfTheSunVanish(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, MIDDLE, MIDDLE, 1.0);
		ItemStack first = take(player, false);
		ItemStack kept = first.copy();
		first.inventoryTick(helper.getLevel(), player, null);
		boolean real = !first.isEmpty();
		player.getInventory().clearContent();
		SkyBodies.bringBack(helper.getLevel().getServer());
		ItemStack again = take(player, false);
		kept.inventoryTick(helper.getLevel(), player, null);
		again.inventoryTick(helper.getLevel(), player, null);
		boolean oldGone = kept.isEmpty();
		boolean newStays = !again.isEmpty();
		ItemStack spare = again.copy();
		SkyBodies.bringBack(helper.getLevel().getServer());
		spare.inventoryTick(helper.getLevel(), player, null);

		helper.assertTrue(real, "the one just taken stays");
		helper.assertTrue(oldGone, "a copy from the time before vanishes, even with the moon gone again");
		helper.assertTrue(newStays, "the new one stays");
		helper.assertTrue(spare.isEmpty(), "and nothing is left over once it is back");
		helper.succeed();
	}

	@GameTest(structure = YARD, environment = "leavingsky")
	public static void theSunGoesHomeWhenItsHolderLeaves(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, MIDDLE, MIDDLE, 1.0);
		boolean taken = !take(player, true).isEmpty();
		ForgeEventFactory.firePlayerLoggedOut(player);
		helper.assertTrue(taken, "the sun should have been taken");
		helper.assertFalse(SkyBodies.isGone(true), "and be back in the sky");
		helper.assertTrue(player.getInventory().isEmpty(), "and out of their pockets");
		helper.succeed();
	}
}
