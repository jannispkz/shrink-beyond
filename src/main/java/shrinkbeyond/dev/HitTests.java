package shrinkbeyond.dev;

import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.component.KineticWeapon;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.core.component.DataComponents;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.giant.GiantHand;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinySize;

/** Blows and weapons between those of different sizes. */
@GameTestNamespace(ShrinkBeyond.ID)
public class HitTests {
	private static final String EMPTY = Testing.EMPTY;
	private static final String YARD = "shrinkbeyond:yard";
	private static final Vec3 STAND = new Vec3(2.5, 2.0, 2.0);

	private static void floor(GameTestHelper helper, int size, int height) {
		for (int x = 0; x < size; x++) {
			for (int z = 0; z < size; z++) {
				helper.setBlock(new BlockPos(x, height, z), Blocks.STONE);
			}
		}
	}

	private static ServerPlayer tiny(GameTestHelper helper) {
		floor(helper, 5, 1);
		ServerPlayer player = Testing.tiny(helper, STAND, Items.AIR);
		player.setYRot(0.0F);
		player.setYHeadRot(0.0F);
		return player;
	}

	/** A monster as small as someone tiny. */
	private static <T extends Mob> T small(GameTestHelper helper, EntityType<T> type, Vec3 at) {
		T mob = helper.spawnWithNoFreeWill(type, at);
		mob.getAttribute(Attributes.SCALE).setBaseValue(TinySize.TINY_SCALE);
		mob.refreshDimensions();
		return mob;
	}

	private static Cow littleCow(GameTestHelper helper, Vec3 at) {
		Cow cow = helper.spawnWithNoFreeWill(EntityTypes.COW, at);
		TinyAnimals.shrink(cow);
		return cow;
	}

	private static ItemStack enchanted(GameTestHelper helper, ItemStack stack, ResourceKey<Enchantment> enchantment, int level) {
		stack.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(enchantment), level);
		return stack;
	}

	private static ItemStack tinyThing(Item item) {
		return TinyItem.shrink(new ItemStack(item));
	}

	/** Stands them there with the weapon ready, wound up for a full blow. */
	private static void ready(GameTestHelper helper, ServerPlayer player, Vec3 at, ItemStack weapon) {
		player.setItemInHand(InteractionHand.MAIN_HAND, weapon);
		Testing.move(helper, player, at);
		for (int i = 0; i < 40; i++) {
			player.doTick();
		}
		Testing.move(helper, player, at);
		player.setOnGround(true);
	}

	private static void swing(ServerPlayer player, LivingEntity target, float fallen) {
		target.damageCooldownTime = 0;
		player.setOnGround(fallen == 0.0F);
		player.fallDistance = fallen;
		player.attack(target);
	}

	@GameTest(structure = EMPTY)
	public static void tinyFlamesDoNotCatchOnTheBig(GameTestHelper helper) {
		ServerPlayer player = tiny(helper);
		Cow big = helper.spawnWithNoFreeWill(EntityTypes.COW, new Vec3(2.5, 2.0, 3.5));
		Cow little = littleCow(helper, new Vec3(1.5, 2.0, 2.1));
		ready(helper, player, STAND, enchanted(helper, tinyThing(Items.DIAMOND_SWORD), Enchantments.FIRE_ASPECT, 2));
		swing(player, big, 0.0F);
		helper.assertTrue(big.getHealth() < big.getMaxHealth(), "the blow itself lands");
		helper.assertFalse(big.isOnFire(), "a tiny flame caught on a cow");
		swing(player, little, 0.0F);
		helper.assertTrue(little.isOnFire(), "someone their own size burns");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void tinySwordsSweepOnlyWhatIsClose(GameTestHelper helper) {
		ServerPlayer player = tiny(helper);
		Vec3 ahead = STAND.add(0.0, 0.0, 1.5 / 16);
		Cow target = littleCow(helper, ahead);
		Cow near = littleCow(helper, ahead.add(1.0 / 16, 0.0, 0.0));
		Cow far = littleCow(helper, ahead.add(-9.0 / 16, 0.0, 0.0));
		ready(helper, player, STAND, tinyThing(Items.DIAMOND_SWORD));
		swing(player, target, 0.0F);
		helper.assertTrue(target.getHealth() < target.getMaxHealth(), "the one aimed at");
		helper.assertTrue(near.getHealth() < near.getMaxHealth(), "the one right beside it");
		helper.assertValueEqual(far.getHealth(), far.getMaxHealth(), "one nine pixels off");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void bigBlowsGoThroughATinyShield(GameTestHelper helper) {
		ServerPlayer player = tiny(helper);
		// Nobody can be hurt just after arriving.
		for (int i = 0; i < 70; i++) {
			player.tick();
		}
		Testing.move(helper, player, STAND);
		Zombie big = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, new Vec3(2.5, 2.0, 3.0));
		Zombie little = small(helper, EntityTypes.ZOMBIE, new Vec3(2.5, 2.0, 2.2));
		player.setItemInHand(InteractionHand.MAIN_HAND, tinyThing(Items.SHIELD));
		player.gameMode.useItem(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
		for (int i = 0; i < 10; i++) {
			player.doTick();
		}
		Testing.move(helper, player, STAND);
		helper.assertTrue(player.isBlocking(), "not blocking");
		little.doHurtTarget(helper.getLevel(), player);
		helper.assertValueEqual(player.getHealth(), player.getMaxHealth(), "health after someone their size");
		int wear = player.getMainHandItem().getDamageValue();
		player.damageCooldownTime = 0;
		big.doHurtTarget(helper.getLevel(), player);
		helper.assertTrue(player.getHealth() < player.getMaxHealth(), "a tiny shield stopped a zombie");
		helper.assertValueEqual(player.getMainHandItem().getDamageValue(), wear, "wear from a blow that went through");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aTinyMaceSmashesAfterATinyDrop(GameTestHelper helper) {
		ServerPlayer player = tiny(helper);
		Cow cow = helper.spawnWithNoFreeWill(EntityTypes.COW, new Vec3(2.5, 2.0, 2.6));
		Cow beside = helper.spawnWithNoFreeWill(EntityTypes.COW, new Vec3(1.2, 2.0, 2.6));
		ready(helper, player, STAND, tinyThing(Items.MACE));
		swing(player, cow, 0.05F);
		float hop = cow.getMaxHealth() - cow.getHealth();
		helper.assertValueEqual((float) player.fallDistance, 0.05F, "a hop under their own height and a half goes on");
		cow.setHealth(cow.getMaxHealth());
		ready(helper, player, STAND, tinyThing(Items.MACE));
		beside.setDeltaMovement(Vec3.ZERO);
		swing(player, cow, 0.25F);
		float smash = cow.getMaxHealth() - cow.getHealth();
		helper.assertTrue(smash > hop * 1.5F, "a drop of four pixels should smash: " + smash + " after a hop's " + hop);
		helper.assertValueEqual((float) player.fallDistance, 0.0F, "the smash ends the fall");
		helper.assertValueEqual(beside.getDeltaMovement(), Vec3.ZERO, "a cow a block off, after a tiny shockwave");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aTinyWindBurstIsATinyGust(GameTestHelper helper) {
		ServerPlayer player = tiny(helper);
		Cow target = helper.spawnWithNoFreeWill(EntityTypes.COW, new Vec3(2.5, 2.0, 3.2));
		Cow big = helper.spawnWithNoFreeWill(EntityTypes.COW, new Vec3(1.2, 2.0, 2.0));
		Cow little = littleCow(helper, STAND.add(2.0 / 16, 0.0, 0.0));
		ready(helper, player, STAND, enchanted(helper, tinyThing(Items.MACE), Enchantments.WIND_BURST, 1));
		big.setDeltaMovement(Vec3.ZERO);
		little.setDeltaMovement(Vec3.ZERO);
		swing(player, target, 0.25F);
		helper.assertValueEqual(big.getDeltaMovement(), Vec3.ZERO, "a cow a block off");
		double thrown = little.getDeltaMovement().length();
		helper.assertTrue(thrown > 0.0 && thrown < 0.15, "someone small beside them is blown as hard as that is for their size: " + thrown);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void tinyFistsDoNotBreakNormalThings(GameTestHelper helper) {
		ServerPlayer player = tiny(helper);
		helper.setBlock(new BlockPos(1, 2, 3), Blocks.STONE);
		ItemFrame frame = new ItemFrame(helper.getLevel(), helper.absolutePos(new BlockPos(1, 2, 2)), Direction.NORTH);
		frame.setItem(new ItemStack(Items.DIAMOND), false);
		helper.getLevel().addFreshEntity(frame);
		ArmorStand stand = helper.spawn(EntityTypes.ARMOR_STAND, new Vec3(3.5, 2.0, 2.5));
		Entity boat = helper.spawn(EntityTypes.OAK_BOAT, new Vec3(2.5, 2.0, 3.5));
		Entity cart = helper.spawn(EntityTypes.MINECART, new Vec3(3.5, 2.0, 3.5));
		for (Entity thing : new Entity[] {frame, stand, boat, cart}) {
			for (int i = 0; i < 12; i++) {
				player.attack(thing);
			}
			helper.assertTrue(thing.isAlive(), "a tiny fist broke " + thing.getType());
		}
		helper.assertTrue(frame.getItem().is(Items.DIAMOND), "knocked out of the frame");

		ArmorStand little = helper.spawn(EntityTypes.ARMOR_STAND, new Vec3(1.5, 2.0, 1.5));
		little.getAttribute(Attributes.SCALE).setBaseValue(TinySize.TINY_SCALE);
		little.refreshDimensions();
		player.attack(little);
		player.attack(little);
		helper.assertTrue(little.isRemoved(), "a little stand still comes down");

		ServerPlayer big = Testing.survivor(helper, new Vec3(1.5, 2.0, 1.0), Items.AIR);
		big.attack(frame);
		helper.assertTrue(frame.getItem().isEmpty(), "someone big takes it out of the frame");
		big.attack(stand);
		big.attack(stand);
		helper.assertTrue(stand.isRemoved(), "someone big breaks the stand");
		helper.succeed();
	}

	private static ServerPlayer giant(GameTestHelper helper, Vec3 at, ItemStack weapon) {
		ServerPlayer player = Testing.survivor(helper, at, Items.AIR);
		GiantSize.setScale(player, GiantSize.BIG);
		player.refreshDimensions();
		ready(helper, player, at, weapon);
		return player;
	}

	@GameTest(structure = YARD, environment = "quiet")
	public static void aGiantsJumpIsNoSmash(GameTestHelper helper) {
		floor(helper, 24, 0);
		ServerPlayer player = giant(helper, new Vec3(12.5, 1.0, 12.5), new ItemStack(Items.MACE));
		// One thing at a time.
		player.setShiftKeyDown(true);
		IronGolem golem = helper.spawnWithNoFreeWill(EntityTypes.IRON_GOLEM, new Vec3(12.5, 1.0, 15.5));
		swing(player, golem, 0.01F);
		float step = golem.getMaxHealth() - golem.getHealth();
		golem.setHealth(golem.getMaxHealth());
		ready(helper, player, new Vec3(12.5, 1.0, 12.5), player.getMainHandItem());
		swing(player, golem, 3.0F);
		helper.assertValueEqual(golem.getMaxHealth() - golem.getHealth(), step, "damage after a drop under their size and a half");
		helper.assertValueEqual((float) player.fallDistance, 3.0F, "and the fall goes on");
		golem.setHealth(golem.getMaxHealth());
		ready(helper, player, new Vec3(12.5, 1.0, 12.5), player.getMainHandItem());
		swing(player, golem, 12.0F);
		helper.assertTrue(golem.getMaxHealth() - golem.getHealth() > step, "a fall of three of their heights smashes");
		helper.assertValueEqual((float) player.fallDistance, 0.0F, "the smash ends the fall");
		helper.succeed();
	}

	@GameTest(structure = YARD, environment = "quiet")
	public static void aGiantsWeaponCountsForAllItCatches(GameTestHelper helper) {
		floor(helper, 24, 0);
		ServerPlayer player = giant(helper, new Vec3(12.5, 1.0, 12.5), new ItemStack(Items.IRON_SWORD));
		IronGolem target = helper.spawnWithNoFreeWill(EntityTypes.IRON_GOLEM, new Vec3(12.5, 1.0, 16.5));
		IronGolem next = helper.spawnWithNoFreeWill(EntityTypes.IRON_GOLEM, new Vec3(13.5, 1.0, 16.5));
		GiantHand.sweep(player, target);
		float plain = next.getMaxHealth() - next.getHealth();
		next.setHealth(next.getMaxHealth());
		next.damageCooldownTime = 0;
		ItemStack sword = enchanted(helper, new ItemStack(Items.IRON_SWORD), Enchantments.SHARPNESS, 5);
		ready(helper, player, new Vec3(12.5, 1.0, 12.5), enchanted(helper, sword, Enchantments.FIRE_ASPECT, 1));
		GiantHand.sweep(player, target);
		float sharp = next.getMaxHealth() - next.getHealth();
		helper.assertTrue(plain > 0.0F && sharp > plain, "Sharpness on the one beside: " + sharp + " against " + plain);
		helper.assertTrue(next.isOnFire(), "Fire Aspect on the one beside");
		helper.succeed();
	}

	private static void jab(ServerPlayer player) {
		player.getMainHandItem().get(DataComponents.PIERCING_WEAPON).attack(player, EquipmentSlot.MAINHAND);
	}

	/** Holds the spear out for as long as it does the most, going this fast, in blocks a tick. */
	private static void charge(ServerPlayer player, double speed) {
		ItemStack spear = player.getMainHandItem();
		KineticWeapon how = spear.get(DataComponents.KINETIC_WEAPON);
		player.setKnownMovement(player.getLookAngle().scale(speed));
		how.damageEntities(spear, spear.getUseDuration(player) - how.delayTicks() - 1, player, EquipmentSlot.MAINHAND);
		player.setKnownMovement(Vec3.ZERO);
	}

	private static void lookAt(ServerPlayer player, LivingEntity target) {
		player.lookAt(EntityAnchorArgument.Anchor.EYES, target.getBoundingBox().getCenter());
		player.setYHeadRot(player.getYRot());
	}

	@GameTest(structure = EMPTY)
	public static void tinySpearsReachAsFarAsTheyAreLong(GameTestHelper helper) {
		ServerPlayer player = tiny(helper);
		Cow near = littleCow(helper, STAND.add(0.0, 0.0, 3.5 / 16));
		ready(helper, player, STAND, tinyThing(Items.IRON_SPEAR));
		lookAt(player, near);
		jab(player);
		helper.assertTrue(near.getHealth() < near.getMaxHealth(), "one three steps away");
		near.discard();
		Cow far = littleCow(helper, STAND.add(0.0, 0.0, 8.0 / 16));
		Cow big = helper.spawnWithNoFreeWill(EntityTypes.COW, STAND.add(0.0, 0.0, 2.0));
		ready(helper, player, STAND, tinyThing(Items.IRON_SPEAR));
		lookAt(player, far);
		jab(player);
		helper.assertValueEqual(far.getHealth(), far.getMaxHealth(), "one eight steps away");
		helper.assertValueEqual(big.getHealth(), big.getMaxHealth(), "a cow two blocks away");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aTinyChargeIsAsFastAsItFeels(GameTestHelper helper) {
		ServerPlayer player = tiny(helper);
		Cow target = littleCow(helper, STAND.add(0.0, 0.0, 3.5 / 16));
		ready(helper, player, STAND, tinyThing(Items.IRON_SPEAR));
		lookAt(player, target);
		charge(player, 0.1 / 16);
		helper.assertValueEqual(target.getHealth(), target.getMaxHealth(), "strolling into it");
		ready(helper, player, STAND, tinyThing(Items.IRON_SPEAR));
		lookAt(player, target);
		player.stabbedEntities(hit -> true);
		for (int i = 0; i < 12; i++) {
			player.tick();
		}
		Testing.move(helper, player, STAND);
		lookAt(player, target);
		charge(player, 0.28 / 16);
		float lost = target.getMaxHealth() - target.getHealth();
		// Sprinting is 5.6 blocks a second, so a normal player does 1 and 5 with an iron spear.
		helper.assertTrue(Math.abs(lost - 6.0F) < 0.1F, "a sprint into it did " + lost);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aNormalSpearIsTooBigForTheTiny(GameTestHelper helper) {
		ServerPlayer player = tiny(helper);
		Cow target = littleCow(helper, STAND.add(0.0, 0.0, 3.5 / 16));
		ready(helper, player, STAND, new ItemStack(Items.NETHERITE_SPEAR));
		lookAt(player, target);
		jab(player);
		float lost = target.getMaxHealth() - target.getHealth();
		helper.assertTrue(Math.abs(lost - 1.0F) < 0.1F, "no better than a fist, not " + lost);
		player.gameMode.useItem(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
		helper.assertFalse(player.isUsingItem(), "lifted for a charge");
		player.setItemInHand(InteractionHand.MAIN_HAND, tinyThing(Items.NETHERITE_SPEAR));
		player.gameMode.useItem(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
		helper.assertTrue(player.isUsingItem(), "a tiny one can be");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void lungesAreAsLongAsTheOneLunging(GameTestHelper helper) {
		ServerPlayer player = tiny(helper);
		ready(helper, player, STAND, enchanted(helper, tinyThing(Items.IRON_SPEAR), Enchantments.LUNGE, 3));
		player.setDeltaMovement(Vec3.ZERO);
		jab(player);
		double leap = player.getDeltaMovement().length();
		helper.assertTrue(Math.abs(leap - 3 * 0.458 / 16) < 0.01, "leapt at " + leap);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void arrowsPassTheTinyCloseBy(GameTestHelper helper) {
		floor(helper, 5, 1);
		Cow cow = littleCow(helper, new Vec3(2.5, 2.0, 2.5));
		Vec3 from = helper.absoluteVec(new Vec3(2.5 + 3.0 / 16, 2.05, 1.0));
		Arrow arrow = new Arrow(helper.getLevel(), from.x, from.y, from.z, new ItemStack(Items.ARROW), null);
		arrow.tickCount = 20;
		arrow.setNoGravity(true);
		arrow.setDeltaMovement(0.0, 0.0, 1.0);
		helper.getLevel().addFreshEntity(arrow);
		helper.runAfterDelay(8, () -> {
			helper.assertValueEqual(cow.getHealth(), cow.getMaxHealth(), "one that passed three pixels beside it");
			Vec3 middle = helper.absoluteVec(new Vec3(2.5, 2.05, 1.0));
			Arrow second = new Arrow(helper.getLevel(), middle.x, middle.y, middle.z, new ItemStack(Items.ARROW), null);
			second.tickCount = 20;
			second.setNoGravity(true);
			second.setDeltaMovement(0.0, 0.0, 1.0);
			helper.getLevel().addFreshEntity(second);
			helper.runAfterDelay(8, () -> {
				helper.assertTrue(cow.getHealth() < cow.getMaxHealth(), "one right at it");
				helper.succeed();
			});
		});
	}
}
