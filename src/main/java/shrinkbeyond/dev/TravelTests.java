package shrinkbeyond.dev;

import java.util.List;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.little.LittleArrow;
import shrinkbeyond.little.LittleBoat;
import shrinkbeyond.little.LittleHook;
import shrinkbeyond.little.LittleThrown;
import shrinkbeyond.little.LittleTrident;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** Tiny things to shoot, throw and travel with. */
@GameTestHolder(ShrinkBeyond.ID)
public class TravelTests {
	private static final String EMPTY = Testing.EMPTY;
	private static final double SCALE = TinySize.TINY_SCALE;
	/** The block of air the pools are poured in, over the middle of the floor. */
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	/** A tiny player on the floor, looking along z. */
	private static ServerPlayer player(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = Testing.tiny(helper, new Vec3(2.5, 2.0, 2.1), Items.AIR);
		player.setYRot(0.0F);
		player.setYHeadRot(0.0F);
		return player;
	}

	private static ItemStack tiny(Item item, int count) {
		return TinyItem.shrink(new ItemStack(item, count));
	}

	private static ItemStack enchanted(GameTestHelper helper, Item item, ResourceKey<Enchantment> enchantment, int level) {
		ItemStack stack = new ItemStack(item);
		stack.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(enchantment), level);
		return TinyItem.shrink(stack);
	}

	private static void use(ServerPlayer player) {
		player.gameMode.useItem(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
	}

	/** Holds right click this long and lets go. */
	private static void hold(ServerPlayer player, int ticks) {
		use(player);
		for (int tick = 0; tick < ticks; tick++) {
			player.doTick();
		}
		player.releaseUsingItem();
	}

	private static <T extends Entity> List<T> all(GameTestHelper helper, Class<T> kind) {
		return helper.getLevel().getEntitiesOfClass(kind, new AABB(helper.absolutePos(BLOCK)).inflate(3.0));
	}

	private static <T extends Entity> T only(GameTestHelper helper, Class<T> kind) {
		List<T> found = all(helper, kind);
		helper.assertValueEqual(found.size(), 1, kind.getSimpleName());
		return found.getFirst();
	}

	private static void fly(Entity entity, int ticks) {
		for (int tick = 0; tick < ticks && !entity.isRemoved(); tick++) {
			entity.tick();
		}
	}

	/** A new player cannot be hurt for the first three seconds. */
	private static void wake(ServerPlayer player) {
		for (int tick = 0; tick < 61; tick++) {
			player.tick();
		}
	}

	private static boolean holds(ItemStack stack, Item item) {
		return TinyItem.isTiny(stack) && TinyItem.grow(stack).is(item);
	}

	private static boolean lies(GameTestHelper helper, Item item) {
		return all(helper, ItemEntity.class).stream().anyMatch(dropped -> holds(dropped.getItem(), item));
	}

	// Bows

	@GameTest(template = EMPTY)
	public static void tinyBowsShootTinyArrows(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.BOW, 1));
		player.getInventory().setItem(9, new ItemStack(Items.ARROW, 5));
		use(player);
		helper.assertFalse(player.isUsingItem(), "a normal arrow does not fit");
		player.getInventory().setItem(10, tiny(Items.ARROW, 3));
		hold(player, 25);
		LittleArrow arrow = only(helper, LittleArrow.class);
		double speed = arrow.getDeltaMovement().length();
		helper.assertTrue(Math.abs(speed - 3.0 * SCALE) < 0.1 * SCALE && arrow.isCritArrow(), "a full draw, going " + speed);
		helper.assertValueEqual(player.getInventory().getItem(10).getCount(), 2, "tiny arrows left");
		helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 1, "wear");
		fly(arrow, 100);
		arrow.shakeTime = 0;
		ServerPlayer big = Testing.survivor(helper, new Vec3(2.5, 2.0, 2.1), Items.AIR);
		arrow.playerTouch(big);
		helper.assertTrue(!arrow.isRemoved() && big.getInventory().isEmpty(), "somebody big swept it up in passing");
		arrow.playerTouch(player);
		helper.assertValueEqual(player.getInventory().getItem(10).getCount(), 3, "picked up again");

		hold(player, 25);
		LittleArrow second = only(helper, LittleArrow.class);
		fly(second, 100);
		second.shakeTime = 0;
		big.setShiftKeyDown(true);
		second.playerTouch(big);
		helper.assertTrue(second.isRemoved() && holds(big.getInventory().getItem(0), Items.ARROW), "somebody big who crouches gets it");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void tinyArrowsHurtTheTinyAsMuchAsBigOnes(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		ServerPlayer target = Testing.tiny(helper, new Vec3(2.5, 2.0, 2.4), Items.AIR);
		wake(target);
		helper.getLevel().addNewPlayer(target);
		player.setItemInHand(InteractionHand.MAIN_HAND, enchanted(helper, Items.BOW, Enchantments.POWER, 5));
		player.getInventory().setItem(9, tiny(Items.ARROW, 1));
		hold(player, 25);
		// The test server does not let players hurt each other by itself.
		boolean pvp = helper.getLevel().getServer().isPvpAllowed();
		helper.getLevel().getServer().setPvpAllowed(true);
		fly(only(helper, LittleArrow.class), 40);
		helper.getLevel().getServer().setPvpAllowed(pvp);
		float lost = target.getMaxHealth() - target.getHealth();
		helper.getLevel().removePlayerImmediately(target, Entity.RemovalReason.DISCARDED);
		// A plain bow does 11 at the very most. Power V does some 15, a little less when the aim wobbles.
		helper.assertTrue(lost >= 12.0F, "lost " + lost);
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void tinyArrowsOnlyPrickTheBig(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		ServerPlayer target = Testing.survivor(helper, new Vec3(2.5, 2.0, 2.6), Items.AIR);
		wake(target);
		helper.getLevel().addNewPlayer(target);
		ItemStack bow = new ItemStack(Items.BOW);
		var enchantments = helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		bow.enchant(enchantments.getOrThrow(Enchantments.POWER), 5);
		bow.enchant(enchantments.getOrThrow(Enchantments.PUNCH), 2);
		bow.enchant(enchantments.getOrThrow(Enchantments.FLAME), 1);
		player.setItemInHand(InteractionHand.MAIN_HAND, TinyItem.shrink(bow));
		player.getInventory().setItem(9, TinyItem.shrink(PotionContents.createItemStack(Items.TIPPED_ARROW, Potions.HARMING)));
		hold(player, 25);
		LittleArrow arrow = only(helper, LittleArrow.class);
		helper.assertTrue(arrow.isOnFire(), "not a flame arrow");
		target.setDeltaMovement(Vec3.ZERO);
		boolean pvp = helper.getLevel().getServer().isPvpAllowed();
		helper.getLevel().getServer().setPvpAllowed(true);
		fly(arrow, 40);
		helper.getLevel().getServer().setPvpAllowed(pvp);
		float lost = target.getMaxHealth() - target.getHealth();
		double shoved = target.getDeltaMovement().horizontalDistance();
		boolean burning = target.getRemainingFireTicks() > 0;
		boolean affected = !target.getActiveEffects().isEmpty();
		helper.getLevel().removePlayerImmediately(target, Entity.RemovalReason.DISCARDED);
		helper.assertTrue(lost > 0.0F && lost <= 2.0F, "lost " + lost);
		helper.assertTrue(shoved < 0.1, "shoved " + shoved);
		helper.assertFalse(burning || affected, "burning " + burning + ", affected " + affected);
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void theTinyCannotUseNormalWeapons(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.getInventory().setItem(9, new ItemStack(Items.ARROW, 5));
		for (Item weapon : new Item[] {Items.BOW, Items.CROSSBOW, Items.TRIDENT}) {
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(weapon));
			use(player);
			helper.assertFalse(player.isUsingItem(), "could draw a normal " + weapon);
		}
		for (Item thrown : new Item[] {
			Items.SNOWBALL, Items.EGG, Items.ENDER_PEARL, Items.WIND_CHARGE, Items.EXPERIENCE_BOTTLE, Items.SPLASH_POTION, Items.LINGERING_POTION
		}) {
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(thrown));
			use(player);
			helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "threw a normal " + thrown);
		}
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void tinyPotionsDoLittleToTheBig(GameTestHelper helper) {
		floor(helper);
		Pig standing = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(1.5, 2.0, 3.5));
		Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(3.5, 2.0, 1.5));
		float full = pig.getHealth();
		// Onto a pig's feet, which a splash hurts a little.
		Vec3 aim = helper.absoluteVec(new Vec3(3.5, 2.2, 1.5));
		LittleThrown.shoot(helper.getLevel(), aim, new Vec3(0.0, -1.0, 0.0), PotionContents.createItemStack(Items.SPLASH_POTION, Potions.STRONG_HARMING), false);
		fly(only(helper, LittleThrown.class), 40);
		float lost = full - pig.getHealth();
		helper.assertTrue(lost > 0.0F && lost <= 2.0F, "the splash took " + lost);
		// And under the feet of someone standing where a cloud is left.
		Vec3 feet = helper.absoluteVec(new Vec3(1.5, 2.2, 1.5));
		LittleThrown.shoot(helper.getLevel(), feet, new Vec3(0.0, -1.0, 0.0), PotionContents.createItemStack(Items.LINGERING_POTION, Potions.POISON), false);
		fly(only(helper, LittleThrown.class), 40);
		AreaEffectCloud cloud = only(helper, AreaEffectCloud.class);
		standing.setPos(cloud.getX(), cloud.getY(), cloud.getZ());
		for (int tick = 0; tick < 30 && !cloud.isRemoved(); tick++) {
			cloud.tickCount++;
			cloud.tick();
		}
		MobEffectInstance poison = standing.getEffect(MobEffects.POISON);
		helper.assertTrue(poison != null && poison.getDuration() < 40, "from the cloud " + poison);
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void tinyCrossbowsLoadAndShoot(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.CROSSBOW, 1));
		player.getInventory().setItem(9, tiny(Items.ARROW, 2));
		hold(player, 10);
		helper.assertFalse(CrossbowItem.isCharged(player.getMainHandItem()), "let go too soon");
		// Held far past full, it is still there and loads.
		hold(player, 60);
		helper.assertTrue(CrossbowItem.isCharged(player.getMainHandItem()), "not loaded: " + player.getMainHandItem());
		helper.assertValueEqual(player.getInventory().getItem(9).getCount(), 1, "arrows left");
		use(player);
		helper.assertFalse(CrossbowItem.isCharged(player.getMainHandItem()), "still loaded");
		double speed = only(helper, LittleArrow.class).getDeltaMovement().length();
		helper.assertTrue(Math.abs(speed - 3.15 * SCALE) < 0.1 * SCALE, "going " + speed);
		helper.assertTrue(only(helper, LittleArrow.class).shotFromCrossbow(), "not known to be from a crossbow");
		AdvancementHolder first = helper.getLevel().getServer().getAdvancements().get(ResourceLocation.withDefaultNamespace("adventure/ol_betsy"));
		helper.assertTrue(player.getAdvancements().getOrStartProgress(first).isDone(), "no advancement for the first shot");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void tinyCrossbowsShootTinyRockets(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.CROSSBOW, 1));
		player.setItemInHand(InteractionHand.OFF_HAND, tiny(Items.FIREWORK_ROCKET, 1));
		hold(player, 30);
		use(player);
		helper.assertTrue(holds(only(helper, LittleThrown.class).getItem(), Items.FIREWORK_ROCKET) || only(helper, LittleThrown.class).getItem().is(Items.FIREWORK_ROCKET), "no rocket");
		helper.assertTrue(player.getOffhandItem().isEmpty(), "rocket not used up");
		helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 3, "wear");
		helper.succeed();
	}

	// Throwing

	@GameTest(template = EMPTY)
	public static void tinyPearlsTakeYouThere(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		wake(player);
		player.setXRot(20.0F);
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.ENDER_PEARL, 3));
		Vec3 from = player.position();
		use(player);
		use(player);
		helper.assertValueEqual(player.getMainHandItem().getCount(), 2, "one at a time");
		fly(only(helper, LittleThrown.class), 100);
		double moved = player.position().subtract(from).horizontalDistance();
		helper.assertTrue(moved > 2 * SCALE && moved < 1.0, "moved " + moved);
		helper.assertTrue(Math.abs(player.getY() - from.y) < 0.01, "ended at height " + (player.getY() - from.y));
		helper.assertValueEqual(player.getMaxHealth() - player.getHealth(), 5.0F, "the price");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void tinyWindChargesThrowYouUp(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setXRot(90.0F);
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.WIND_CHARGE, 2));
		use(player);
		LittleThrown charge = only(helper, LittleThrown.class);
		// A gust only moves who is really in the world.
		helper.getLevel().addNewPlayer(player);
		fly(charge, 20);
		helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
		helper.assertTrue(player.getDeltaMovement().y > 0.2 * SCALE, "thrown at " + player.getDeltaMovement());
		helper.succeed();
	}

	// Rockets and gliding

	@GameTest(template = EMPTY)
	public static void tinyRocketsGoUpFromTheGround(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.FIREWORK_ROCKET, 2));
		Testing.rightClick(player, Testing.hit(helper, new BlockPos(2, 1, 2), Direction.UP, 8.0, 16.0, 3.0));
		helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "rockets left");
		LittleThrown rocket = only(helper, LittleThrown.class);
		double start = rocket.getY();
		fly(rocket, 20);
		double climbed = rocket.getY() - start;
		helper.assertTrue(climbed > 4 * SCALE && climbed < 2.0, "climbed " + climbed);
		fly(rocket, 60);
		helper.assertTrue(rocket.isRemoved(), "never went off");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void tinyRocketsPushTinyGliders(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
		rocket.set(DataComponents.FIREWORKS, new Fireworks(0, List.of(new FireworkExplosion(
			FireworkExplosion.Shape.LARGE_BALL, it.unimi.dsi.fastutil.ints.IntList.of(0xFF0000), it.unimi.dsi.fastutil.ints.IntList.of(), false, false))));
		player.setItemInHand(InteractionHand.MAIN_HAND, TinyItem.shrink(rocket));
		use(player);
		helper.assertTrue(all(helper, FireworkRocketEntity.class).isEmpty(), "only while gliding");
		Cow cow = helper.spawnWithNoFreeWill(EntityType.COW, new BlockPos(3, 2, 2));
		player.startFallFlying();
		use(player);
		helper.assertTrue(player.getMainHandItem().isEmpty(), "rocket not used up");
		FireworkRocketEntity boost = only(helper, FireworkRocketEntity.class);
		boost.tick();
		double push = player.getDeltaMovement().length();
		helper.assertTrue(push > 0.5 * SCALE && push < 1.5 * SCALE, "boosted to " + push);
		fly(boost, 80);
		helper.assertTrue(boost.isRemoved(), "never went off");
		helper.assertValueEqual(cow.getHealth(), cow.getMaxHealth(), "a cow a block away");
		helper.succeed();
	}

	/** How far someone gets in half a second of gliding, level and then a little down. */
	private static Vec3 glide(GameTestHelper helper, ServerPlayer player) {
		// Low enough that nobody's head is in the ceiling of the test area.
		Testing.move(helper, player, new Vec3(2.5, 3.5, 0.5));
		player.setOnGround(false);
		player.setDeltaMovement(Vec3.ZERO);
		player.setXRot(20.0F);
		player.setYRot(0.0F);
		helper.assertTrue(player.tryToStartFallFlying(), "wings do not open");
		Vec3 from = player.position();
		for (int tick = 0; tick < 10; tick++) {
			player.travel(Vec3.ZERO);
		}
		return player.position().subtract(from);
	}

	@GameTest(template = EMPTY)
	public static void elytraGlideBySize(GameTestHelper helper) {
		ServerPlayer big = Testing.survivor(helper, new Vec3(2.5, 5.0, 0.5), Items.AIR);
		big.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
		Vec3 far = glide(helper, big);
		ServerPlayer small = Testing.tiny(helper, new Vec3(2.5, 5.0, 0.5), Items.AIR);
		small.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
		Vec3 near = glide(helper, small);
		helper.assertTrue(far.z > 0.2 && near.subtract(far.scale(SCALE)).length() < 0.05 * far.length() * SCALE, "big " + far + " tiny " + near.scale(1 / SCALE));
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void tinyElytraAreWornAndGlide(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.ELYTRA, 1));
		use(player);
		helper.assertTrue(holds(player.getItemBySlot(EquipmentSlot.CHEST), Items.ELYTRA), "not worn: " + player.getItemBySlot(EquipmentSlot.CHEST));
		glide(helper, player);
		helper.assertTrue(player.getItemBySlot(EquipmentSlot.CHEST).canElytraFly(player), "stopped gliding");
		ServerPlayer big = Testing.survivor(helper, new Vec3(1.5, 5.0, 0.5), Items.AIR);
		big.setItemSlot(EquipmentSlot.CHEST, tiny(Items.ELYTRA, 1));
		big.setOnGround(false);
		helper.assertFalse(big.tryToStartFallFlying(), "tiny wings carried someone big");
		helper.succeed();
	}

	// Trident

	@GameTest(template = EMPTY)
	public static void tinyTridentsFlyAndArePickedUp(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.TRIDENT, 1));
		hold(player, 5);
		helper.assertTrue(all(helper, LittleTrident.class).isEmpty(), "let go too soon");
		hold(player, 15);
		LittleTrident trident = only(helper, LittleTrident.class);
		helper.assertTrue(player.getMainHandItem().isEmpty(), "still in hand");
		double speed = trident.getDeltaMovement().length();
		helper.assertTrue(Math.abs(speed - 2.5 * SCALE) < 0.1 * SCALE, "going " + speed);
		fly(trident, 100);
		trident.shakeTime = 0;
		trident.playerTouch(player);
		helper.assertTrue(holds(player.getInventory().getItem(0), Items.TRIDENT), "not picked up: " + player.getInventory().getItem(0));
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void tinyTridentsHitWhoeverIsRightInFront(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		for (int pixels = 1; pixels <= 6; pixels++) {
			Cow cow = new Cow(EntityType.COW, helper.getLevel());
			cow.setNoAi(true);
			cow.setPos(player.position().add(0.0, 0.0, pixels * SCALE + cow.getBbWidth() / 2.0));
			helper.getLevel().addFreshEntity(cow);
			player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.TRIDENT, 1));
			hold(player, 15);
			LittleTrident trident = only(helper, LittleTrident.class);
			fly(trident, 20);
			helper.assertTrue(cow.getHealth() < cow.getMaxHealth(), "missed from " + pixels + " pixels away");
			trident.discard();
			cow.discard();
		}
		helper.succeed();
	}

	@GameTest(template = EMPTY, skyAccess = true)
	public static void channelingWorksOnATinyTrident(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ServerPlayer player = player(helper);
		Cow cow = new Cow(EntityType.COW, level);
		cow.setNoAi(true);
		cow.setPos(player.position().add(0.0, 0.0, 1.0));
		level.addFreshEntity(cow);
		player.setItemInHand(InteractionHand.MAIN_HAND, enchanted(helper, Items.TRIDENT, Enchantments.CHANNELING, 1));
		float rain = level.getRainLevel(1.0F);
		float thunder = level.getThunderLevel(1.0F);
		// A thunderstorm for this moment only, the other tests go on in the sun.
		level.setRainLevel(1.0F);
		level.setThunderLevel(1.0F);
		hold(player, 15);
		LittleTrident trident = only(helper, LittleTrident.class);
		fly(trident, 40);
		level.setRainLevel(rain);
		level.setThunderLevel(thunder);
		List<LightningBolt> bolts = all(helper, LightningBolt.class);
		boolean hit = cow.getHealth() < cow.getMaxHealth();
		bolts.forEach(Entity::discard);
		trident.discard();
		cow.discard();
		helper.assertTrue(hit, "missed the cow");
		helper.assertValueEqual(bolts.size(), 1, "bolts of lightning");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void tinyTridentsComeBackWithLoyalty(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setXRot(-30.0F);
		player.setItemInHand(InteractionHand.MAIN_HAND, enchanted(helper, Items.TRIDENT, Enchantments.LOYALTY, 3));
		hold(player, 15);
		LittleTrident trident = only(helper, LittleTrident.class);
		double farthest = 0.0;
		for (int tick = 0; tick < 200 && !trident.isRemoved(); tick++) {
			trident.tick();
			double away = trident.distanceTo(player);
			farthest = Math.max(farthest, away);
			if (farthest > 0.2 && away < 2 * SCALE) {
				trident.playerTouch(player);
			}
		}
		helper.assertTrue(trident.isRemoved() && holds(player.getInventory().getItem(0), Items.TRIDENT), "still out, " + trident.distanceTo(player));
		helper.succeed();
	}

	// Water

	/** Poured water over the floor in front of the player, deep as asked and walled in. */
	private static void pool(GameTestHelper helper, int deep) {
		BlockPos first = helper.absolutePos(BLOCK);
		first = new BlockPos(first.getX() * 16, first.getY() * 16, first.getZ() * 16);
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		for (int x = 2; x <= 13; x++) {
			for (int z = 4; z <= 14; z++) {
				boolean wall = x == 2 || x == 13 || z == 4 || z == 14;
				for (int y = 0; y < deep; y++) {
					pixels.set(first.offset(x, y, z), Pixel.built((wall ? Blocks.STONE : Blocks.WATER).defaultBlockState()));
				}
			}
		}
		helper.assertTrue(pixels.write(), "could not pour");
	}

	@GameTest(template = EMPTY)
	public static void tinyAnglersLandATinyCatch(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		pool(helper, 2);
		// Over the pool, looking down into it.
		Testing.move(helper, player, new Vec3(2.5, 2.0 + 4 * SCALE, 2.0 + 5 * SCALE));
		player.setXRot(45.0F);
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.FISHING_ROD, 1));
		use(player);
		LittleHook hook = only(helper, LittleHook.class);
		helper.assertTrue(player.fishing == hook, "not on the line");
		for (int tick = 0; tick < 4000 && !hook.isBiting(); tick++) {
			hook.tick();
		}
		helper.assertTrue(hook.isBiting(), "nothing bit, hook at " + hook.position().subtract(Vec3.atLowerCornerOf(helper.absolutePos(BLOCK))).scale(16));
		use(player);
		helper.assertTrue(hook.isRemoved() && player.fishing == null, "line still out");
		List<ItemEntity> caught = all(helper, ItemEntity.class);
		helper.assertTrue(!caught.isEmpty() && caught.stream().allMatch(item -> TinyItem.isTiny(item.getItem())), "caught " + caught);
		helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 1, "wear");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void tinyBoatsFloatOnPouredWater(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		pool(helper, 3);
		Testing.move(helper, player, new Vec3(2.5, 2.0 + 4 * SCALE, 2.0 + 7 * SCALE));
		player.setXRot(50.0F);
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.SPRUCE_BOAT, 1));
		use(player);
		helper.assertTrue(player.getMainHandItem().isEmpty(), "boat still in hand");
		LittleBoat boat = only(helper, LittleBoat.class);
		fly(boat, 100);
		double height = (boat.getY() - helper.absoluteVec(new Vec3(0.0, 2.0, 0.0)).y) / SCALE;
		helper.assertTrue(height > 1.8 && height < 3.2 && Math.abs(boat.getDeltaMovement().y) < 0.2 * SCALE, "rides at " + height + " pixels");

		ServerPlayer big = Testing.survivor(helper, new Vec3(2.5, 2.0, 2.5), Items.AIR);
		big.interactOn(boat, InteractionHand.MAIN_HAND);
		helper.assertFalse(big.isPassenger(), "someone big got in");
		player.interactOn(boat, InteractionHand.MAIN_HAND);
		helper.assertTrue(player.getVehicle() == boat, "cannot get in");
		player.stopRiding();
		for (int hit = 0; hit < 10 && !boat.isRemoved(); hit++) {
			boat.hurt(player.damageSources().playerAttack(player), 1.0F);
		}
		helper.assertTrue(boat.isRemoved() && lies(helper, Items.SPRUCE_BOAT), "no tiny boat back");
		helper.succeed();
	}

	// Looking around

	@GameTest(template = EMPTY)
	public static void tinySpyglassesAndMapsWork(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.SPYGLASS, 1));
		use(player);
		helper.assertTrue(player.isScoping(), "no zoom");
		player.releaseUsingItem();
		// Looking for a whole minute does not use it up.
		use(player);
		for (int tick = 0; tick < 1210; tick++) {
			player.doTick();
		}
		helper.assertTrue(holds(player.getMainHandItem(), Items.SPYGLASS), "spyglass gone: " + player.getMainHandItem());
		player.stopUsingItem();

		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.MAP, 1));
		use(player);
		ItemStack map = player.getMainHandItem();
		helper.assertTrue(holds(map, Items.FILLED_MAP) && map.has(DataComponents.MAP_ID), "no map: " + map);
		player.getInventory().tick();
		helper.succeed();
	}

	// Creatures

	@GameTest(template = EMPTY)
	public static void tinyLeadsAndNameTagsWorkOnCreatures(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		Cow cow = helper.spawnWithNoFreeWill(EntityType.COW, new BlockPos(2, 2, 3));
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.LEAD, 1));
		player.interactOn(cow, InteractionHand.MAIN_HAND);
		helper.assertTrue(cow.getLeashHolder() == player && player.getMainHandItem().isEmpty(), "not on the lead");
		double rope = player.getRopeHoldPosition(1.0F).y - player.getY();
		helper.assertTrue(rope > 0.0 && rope < player.getBbHeight(), "rope held at " + rope);
		player.interactOn(cow, InteractionHand.MAIN_HAND);
		helper.assertTrue(!cow.isLeashed() && lies(helper, Items.LEAD), "no tiny lead back");

		all(helper, ItemEntity.class).forEach(Entity::discard);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LEAD));
		player.interactOn(cow, InteractionHand.MAIN_HAND);
		cow.dropLeash(true, true);
		helper.assertTrue(all(helper, ItemEntity.class).stream().anyMatch(item -> item.getItem().is(Items.LEAD)), "a normal lead stays normal");

		ItemStack tag = new ItemStack(Items.NAME_TAG);
		tag.set(DataComponents.CUSTOM_NAME, Component.literal("Bess"));
		player.setItemInHand(InteractionHand.MAIN_HAND, TinyItem.shrink(tag));
		player.interactOn(cow, InteractionHand.MAIN_HAND);
		helper.assertTrue(cow.hasCustomName() && cow.getCustomName().getString().equals("Bess"), "not named");
		helper.assertTrue(player.getMainHandItem().isEmpty(), "tag not used up");

		// An armour stand is asked first in another way, which takes the click for itself.
		ArmorStand stand = helper.spawn(EntityType.ARMOR_STAND, new Vec3(3.5, 2.0, 2.5));
		player.setItemInHand(InteractionHand.MAIN_HAND, TinyItem.shrink(tag.copy()));
		if (ForgeHooks.onInteractEntityAt(stand, player, new Vec3(0.0, 1.0, 0.0), InteractionHand.MAIN_HAND) == null) {
			stand.interactAt(player, new Vec3(0.0, 1.0, 0.0), InteractionHand.MAIN_HAND);
		}
		helper.assertTrue(stand.hasCustomName() && stand.getCustomName().getString().equals("Bess"), "the armour stand is not named");
		helper.assertTrue(player.getMainHandItem().isEmpty(), "tag for the armour stand not used up");
		helper.succeed();
	}

	// Creative

	@GameTest(template = EMPTY)
	public static void theCreativeTabHasTinyThings(GameTestHelper helper) {
		CreativeModeTabs.tryRebuildTabContents(helper.getLevel().enabledFeatures(), false, helper.getLevel().registryAccess());
		var shown = BuiltInRegistries.CREATIVE_MODE_TAB.get(ShrinkBeyond.id("tiny")).getDisplayItems();
		for (Item item : new Item[] {Items.BOW, Items.ARROW, Items.STONE, Items.SPRUCE_BOAT}) {
			helper.assertTrue(shown.stream().anyMatch(stack -> holds(stack, item)), "no tiny " + item);
		}
		helper.assertTrue(shown.stream().allMatch(TinyItem::isTiny), "something normal sized");
		helper.succeed();
	}
}
