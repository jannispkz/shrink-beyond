package shrinkbeyond.dev;

import net.minecraft.core.registries.Registries;
import net.minecraft.util.Prediction;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.effect.MobEffectInstance;
import java.util.List;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.core.Holder;
import java.lang.reflect.Method;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.car.ToyCar;
import shrinkbeyond.car.ToyCars;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyFurnace;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinyClipContext;
import shrinkbeyond.size.TinyMovement;
import shrinkbeyond.size.TinySize;

/** Tiny things that should work the way the normal ones do. */
@GameTestNamespace(ShrinkBeyond.ID)
public class SurvivalTests {
	private static final String EMPTY = Testing.EMPTY;
	private static final BlockPos FLOOR = new BlockPos(2, 2, 2);

	/** A tiny player standing on a floor of stone. */
	private static ServerPlayer onStone(GameTestHelper helper) {
		helper.setBlock(FLOOR, Blocks.STONE);
		return Testing.tiny(helper, Vec3.atBottomCenterOf(FLOOR.above()), Items.AIR);
	}

	/** Clicks a face of one pixel in the space above the floor. */
	private static void click(GameTestHelper helper, ServerPlayer player, int x, int y, int z, Direction face) {
		Vec3 at = new Vec3(x + 0.5, y + 0.5, z + 0.5).add(Vec3.atLowerCornerOf(face.getUnitVec3i()).scale(0.5));
		Testing.rightClick(player, Testing.hit(helper, FLOOR.above(), face, at.x, at.y, at.z));
	}

	private static BlockState above(GameTestHelper helper, int x, int y, int z) {
		return Pixels.read(helper.getLevel(), helper.absolutePos(FLOOR.above())).get(x, y, z);
	}

	private static void putOnFloor(GameTestHelper helper, ServerPlayer player, ItemStack tiny) {
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny);
		Testing.rightClick(player, Testing.hit(helper, FLOOR, Direction.UP, 4.5, 16, 4.5));
	}

	private static ItemStack tiny(net.minecraft.world.item.Item item, int count) {
		return TinyItem.shrink(new ItemStack(item, count));
	}

	@GameTest(structure = EMPTY)
	public static void tinySprintIsNotExtraFast(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		player.setSprinting(true);
		helper.assertTrue(Math.abs(TinyMovement.speed(player) - TinySize.TINY_SCALE) < 1.0E-6, "sprinting speed " + TinyMovement.speed(player));
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void bigPlayersThrowTinyThingsAsFarAsOthers(GameTestHelper helper) {
		for (int z = 0; z < 5; z++) {
			helper.setBlock(new BlockPos(2, 1, z), Blocks.STONE);
		}
		ServerPlayer big = Testing.survivor(helper, new Vec3(2.5, 2.0, 0.5), Items.AIR);
		ItemEntity item = big.drop(tiny(Items.IRON_INGOT, 1), true, Prediction.SERVER_ONLY);
		for (int tick = 0; tick < 100; tick++) {
			item.tick();
		}
		double distance = item.position().subtract(big.position()).horizontalDistance();
		helper.assertTrue(item.onGround() && distance > 1.5 && distance < 3.5, "landed " + distance + " blocks away");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void tinyThingsWaitForWhoeverDied(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		player.getInventory().setItem(0, tiny(Items.IRON_INGOT, 3));
		player.getInventory().setItem(1, new ItemStack(Items.GOLD_INGOT));
		player.die(player.damageSources().generic());
		var drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(2.0));
		var small = drops.stream().filter(item -> TinyItem.isTiny(item.getItem())).toList();
		var normal = drops.stream().filter(item -> item.getItem().is(Items.GOLD_INGOT) && !TinyItem.isTiny(item.getItem())).toList();
		helper.assertTrue(!small.isEmpty() && small.stream().allMatch(item -> item.getAge() == -32768), "tiny things never despawn");
		helper.assertTrue(!normal.isEmpty() && normal.stream().allMatch(item -> item.getAge() >= 0), "normal things still do");
		helper.succeed();
	}

	// Long enough for a giant tested next door to tread on it, so it runs apart from them.
	@GameTest(structure = EMPTY, maxTicks = 400, environment = "slow")
	public static void tinyFurnaceSmelts(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		putOnFloor(helper, player, tiny(Items.FURNACE, 1));
		helper.assertTrue(above(helper, 4, 0, 4).is(Blocks.FURNACE), "a little furnace stands there");
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		click(helper, player, 4, 0, 4, Direction.UP);
		helper.assertTrue(player.containerMenu instanceof TinyFurnace.Menu, "it opens");
		var menu = player.containerMenu;
		player.getInventory().setItem(9, new ItemStack(Items.RAW_IRON));
		menu.quickMoveStack(player, 3);
		helper.assertTrue(menu.getSlot(0).getItem().isEmpty(), "normal ore does not go in");
		player.getInventory().setItem(9, tiny(Items.RAW_IRON, 1));
		menu.quickMoveStack(player, 3);
		player.getInventory().setItem(9, tiny(Items.COAL, 2));
		menu.quickMoveStack(player, 3);
		helper.assertTrue(!menu.getSlot(0).getItem().isEmpty() && !menu.getSlot(1).getItem().isEmpty(), "tiny ore and coal go in");
		helper.runAfterDelay(20, () -> helper.assertTrue(above(helper, 4, 0, 4).getValue(AbstractFurnaceBlock.LIT), "it burns"));
		helper.runAfterDelay(230, () -> {
			ItemStack ingot = menu.getSlot(2).getItem();
			helper.assertTrue(ItemStack.matches(ingot, tiny(Items.IRON_INGOT, 1)), "a tiny iron ingot, not " + ingot);
			helper.assertValueEqual(menu.getSlot(1).getItem().getCount(), 1, "coal left");
			// Breaking it spills what is inside.
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
			PixelActions.remove(player, new PixelRegion(helper.absolutePos(FLOOR.above()), PixelGrid.index(4, 0, 4), 1));
			helper.assertBlockPresent(Blocks.AIR, FLOOR.above());
			helper.assertValueEqual(Testing.tinyCount(player, Items.IRON_INGOT), 1, "the ingot");
			helper.assertValueEqual(Testing.tinyCount(player, Items.COAL), 1, "the coal");
			helper.assertValueEqual(Testing.tinyCount(player, Items.FURNACE), 1, "the furnace");
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY)
	public static void hitsAndBumpsMoveTinyPlayersALittle(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		player.setDeltaMovement(Vec3.ZERO);
		player.setOnGround(true);
		player.knockback(0.4, 1.0, 0.0, player.damageSources().generic(), 1.0F);
		helper.assertTrue(player.getDeltaMovement().y < 0.03 && player.getDeltaMovement().horizontalDistance() < 0.03, "knocked back " + player.getDeltaMovement());
		player.setDeltaMovement(Vec3.ZERO);
		player.push(0.05, 0.0, 0.0);
		helper.assertTrue(player.getDeltaMovement().x < 0.01, "pushed " + player.getDeltaMovement());
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void noRunningDustInTheAir(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		player.setSprinting(true);
		player.setOnGround(true);
		helper.assertTrue(player.canSpawnSprintParticle(), "no dust on the ground");
		player.setOnGround(false);
		helper.assertFalse(player.canSpawnSprintParticle(), "dust in the middle of a jump");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void tinyPlayersDrinkTinyDrinks(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.MILK_BUCKET, 1));
		player.addEffect(new MobEffectInstance(MobEffects.POISON, 200));
		player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
		helper.assertTrue(player.isUsingItem(), "did not start drinking");
		ItemStack left = player.getMainHandItem().finishUsingItem(helper.getLevel(), player);
		player.stopUsingItem();
		helper.assertFalse(player.hasEffect(MobEffects.POISON), "milk did nothing");
		helper.assertTrue(TinyItem.isTiny(left) && TinyItem.grow(left).is(Items.BUCKET), "a tiny bucket is left, not " + left);

		player.setItemInHand(InteractionHand.MAIN_HAND, TinyItem.shrink(PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS)));
		player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
		left = player.getMainHandItem().finishUsingItem(helper.getLevel(), player);
		helper.assertTrue(player.hasEffect(MobEffects.SPEED), "the potion did nothing");
		helper.assertTrue(TinyItem.isTiny(left) && TinyItem.grow(left).is(Items.GLASS_BOTTLE), "a tiny bottle is left, not " + left);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void differentTinyToolsStayApart(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		ItemStack worn = tiny(Items.DIAMOND_PICKAXE, 1);
		worn.setDamageValue(1000);

		AnvilMenu anvil = new AnvilMenu(1, player.getInventory(), ContainerLevelAccess.NULL);
		anvil.getSlot(0).set(worn.copy());
		anvil.getSlot(1).set(tiny(Items.WOODEN_HOE, 1));
		anvil.createResult();
		helper.assertTrue(anvil.getSlot(2).getItem().isEmpty(), "a hoe does not mend a pickaxe");
		anvil.getSlot(1).set(new ItemStack(Items.DIAMOND));
		anvil.createResult();
		helper.assertTrue(anvil.getSlot(2).getItem().isEmpty(), "a normal diamond does not mend a tiny pickaxe");
		anvil.getSlot(1).set(tiny(Items.DIAMOND, 1));
		anvil.createResult();
		helper.assertTrue(anvil.getSlot(2).getItem().getDamageValue() < 1000, "a tiny diamond does");

		GrindstoneMenu grindstone = new GrindstoneMenu(2, player.getInventory(), ContainerLevelAccess.NULL);
		grindstone.getSlot(0).set(tiny(Items.WOODEN_PICKAXE, 1));
		grindstone.getSlot(1).set(worn.copy());
		helper.assertTrue(grindstone.getSlot(2).getItem().isEmpty(), "two different tools do not become one");
		grindstone.getSlot(0).set(worn.copy());
		helper.assertTrue(!grindstone.getSlot(2).getItem().isEmpty(), "two of the same do");
		helper.succeed();
	}

	/** What a blow of this strength does to the chestplate. */
	private static void wearChestplate(ServerPlayer player, float damage) {
		try {
			Method hurt = LivingEntity.class.getDeclaredMethod("doHurtEquipment", DamageSource.class, float.class, EquipmentSlot[].class);
			hurt.setAccessible(true);
			hurt.invoke(player, player.level().damageSources().cactus(), damage, new EquipmentSlot[] {EquipmentSlot.CHEST});
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	/** It keeps about three in ten of the wear away from armour, at any size, and three in four from tools. */
	@GameTest(structure = EMPTY)
	public static void unbreakingDoesForTinyArmourWhatItDoesForArmour(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		ItemStack chestplate = new ItemStack(Items.IRON_CHESTPLATE);
		chestplate.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.UNBREAKING), 3);
		player.setItemSlot(EquipmentSlot.CHEST, TinyItem.shrink(chestplate));
		int worn = 0;
		for (int i = 0; i < 1000; i++) {
			wearChestplate(player, 1.0F);
			worn += player.getItemBySlot(EquipmentSlot.CHEST).getDamageValue();
			player.getItemBySlot(EquipmentSlot.CHEST).setDamageValue(0);
		}
		helper.assertTrue(worn > 600 && worn < 800, worn + " of 1000 blows wore it down");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void tinyArmourWearsAndShieldsBlock(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		player.setItemSlot(EquipmentSlot.CHEST, tiny(Items.IRON_CHESTPLATE, 1));
		wearChestplate(player, 8.0F);
		helper.assertValueEqual(player.getItemBySlot(EquipmentSlot.CHEST).getDamageValue(), 2, "wear on the chestplate");

		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.SHIELD, 1));
		player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
		helper.assertTrue(player.isUsingItem(), "the shield is up");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void tinyStewLeavesATinyBowl(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		player.getFoodData().setFoodLevel(5);
		ItemStack stew = tiny(Items.MUSHROOM_STEW, 1);
		ItemStack left = stew.finishUsingItem(helper.getLevel(), player);
		helper.assertTrue(ItemStack.matches(left, tiny(Items.BOWL, 1)), "a tiny bowl, not " + left);
		helper.assertTrue(player.getFoodData().getFoodLevel() > 5, "and it filled");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void littleCandlesGoTogether(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		putOnFloor(helper, player, tiny(Items.CANDLE, 3));
		click(helper, player, 4, 0, 4, Direction.UP);
		helper.assertValueEqual(above(helper, 4, 0, 4).getValue(CandleBlock.CANDLES), 2, "candles in one place");
		helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "candles left in the hand");
		PixelActions.remove(player, new PixelRegion(helper.absolutePos(FLOOR.above()), PixelGrid.index(4, 0, 4), 1));
		helper.assertValueEqual(Testing.tinyCount(player, Items.CANDLE), 3, "all of them back");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void littleTorchesCanBePointedAt(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		putOnFloor(helper, player, tiny(Items.TORCH, 1));
		helper.assertTrue(above(helper, 4, 0, 4).is(Blocks.TORCH), "a little torch");
		Vec3 from = helper.absoluteVec(Testing.pixel(FLOOR.above(), 4.5, 6, 4.5));
		Vec3 to = helper.absoluteVec(Testing.pixel(FLOOR.above(), 4.5, -2, 4.5));
		BlockHitResult hit = helper.getLevel().clip(new TinyClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
		helper.assertValueEqual(hit.getBlockPos(), helper.absolutePos(FLOOR.above()), "what is pointed at");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void tinyToyCarsDrive(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		putOnFloor(helper, player, tiny(ToyCars.ITEM.get(), 1));
		helper.assertValueEqual(helper.getLevel().getEntitiesOfClass(ToyCar.class, player.getBoundingBox().inflate(2.0)).size(), 1, "cars on the floor");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void fallsNeverHurtTheTiny(GameTestHelper helper) {
		helper.setBlock(FLOOR, Blocks.STONE);
		ServerPlayer player = Testing.ready(helper.makeMockServerPlayerInLevel());
		Testing.move(helper, player, Vec3.atBottomCenterOf(FLOOR.above()));
		helper.assertTrue(ForgeEventFactory.onLivingFall(player, 30.0F, 1.0F) != null, "a big fall hurts");
		TinySize.setScale(player, TinySize.TINY_SCALE);
		player.refreshDimensions();
		helper.assertTrue(ForgeEventFactory.onLivingFall(player, 30.0F, 1.0F) == null, "a tiny fall does not");

		// Growing back on the way down only counts what comes after.
		player.fallDistance = 30.0F;
		helper.assertTrue(TinySize.grow(player), "room to grow");
		helper.runAfterDelay(15, () -> {
			helper.assertValueEqual((float) player.fallDistance, 0.0F, "fallen after growing");
			helper.getLevel().getServer().getPlayerList().remove(player);
			helper.succeed();
		});
	}

	/** Holds right click long enough to finish what is in the main hand. */
	private static void eat(ServerPlayer player) {
		player.gameMode.useItem(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
		for (int tick = 0; tick < 40; tick++) {
			player.doTick();
		}
	}

	@GameTest(structure = EMPTY)
	public static void tinyMushroomsChangeYourSize(GameTestHelper helper) {
		for (double scale : new double[] {TinySize.TINY_SCALE, TinySize.SPECK_SCALE}) {
			for (var mushroom : new net.minecraft.world.item.Item[] {Items.BROWN_MUSHROOM, Items.RED_MUSHROOM}) {
				ServerPlayer player = onStone(helper);
				TinySize.setScale(player, scale);
				// Going below a speck leaves this world, which the test server does not have.
				if (scale == TinySize.SPECK_SCALE && mushroom == Items.RED_MUSHROOM) {
					continue;
				}
				// A mushroom could grow here, so the click could place it.
				helper.setBlock(FLOOR, Blocks.PODZOL);
				Testing.hold(player, mushroom, 2);
				Testing.rightClick(player, Testing.hit(helper, FLOOR, Direction.UP, 4.5, 16, 4.5));
				helper.assertTrue(player.getMainHandItem().getCount() == 2, "a click on the floor placed " + mushroom);
				eat(player);
				helper.assertTrue(player.getMainHandItem().getCount() == 1 && TinySize.isChanging(player), mushroom + " did nothing at " + scale);
			}
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aTinyMushroomWithNoRoomIsHandedBackTiny(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		helper.setBlock(FLOOR.above(2), Blocks.BEDROCK);
		Testing.hold(player, Items.BROWN_MUSHROOM, 1);
		eat(player);
		var held = player.getInventory().getNonEquipmentItems().stream().filter(stack -> !stack.isEmpty()).toList();
		helper.assertTrue(!TinySize.isChanging(player), "grew into the ceiling");
		helper.assertTrue(held.size() == 1 && TinyItem.isTiny(held.get(0)) && held.get(0).getCount() == 1, "got back " + held);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void sneakingPlacesATinyMushroom(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		helper.setBlock(FLOOR, Blocks.PODZOL);
		Testing.hold(player, Items.BROWN_MUSHROOM, 1);
		player.setShiftKeyDown(true);
		Testing.rightClick(player, Testing.hit(helper, FLOOR, Direction.UP, 4.5, 16, 4.5));
		helper.assertTrue(player.getMainHandItem().isEmpty(), "sneaking did not place it");
		helper.succeed();
	}

	/** Whether a player this size picks up an item this far from their side, measured in their own size. */
	private static boolean picksUp(GameTestHelper helper, double scale, ItemStack stack, double away) {
		ServerPlayer player = onStone(helper);
		TinySize.setScale(player, scale);
		player.refreshDimensions();
		// Someone big only picks up tiny things crouching.
		player.setShiftKeyDown(scale == 1.0 && TinyItem.isTiny(stack));
		ItemEntity item = new ItemEntity(helper.getLevel(), 0.0, 0.0, 0.0, stack);
		item.setPos(player.getX() + player.getBbWidth() / 2.0 + away * scale + item.getBbWidth() / 2.0, player.getY(), player.getZ());
		item.setDeltaMovement(Vec3.ZERO);
		item.setNoGravity(true);
		item.setNoPickUpDelay();
		helper.getLevel().addFreshEntity(item);
		player.doTick();
		boolean taken = !item.isAlive();
		item.discard();
		return taken;
	}

	@GameTest(structure = EMPTY)
	public static void pickingUpReachesAsFarAsYourSize(GameTestHelper helper) {
		List<String> wrong = new java.util.ArrayList<>();
		for (double scale : new double[] {1.0, TinySize.TINY_SCALE, TinySize.SPECK_SCALE}) {
			for (ItemStack stack : List.of(new ItemStack(Items.IRON_INGOT), tiny(Items.IRON_INGOT, 1))) {
				String what = (TinyItem.isTiny(stack) ? "tiny" : "normal") + " item at scale " + scale;
				if (!picksUp(helper, scale, stack.copy(), 0.8)) {
					wrong.add("out of reach: " + what);
				}
				if (picksUp(helper, scale, stack.copy(), 1.3)) {
					wrong.add("from too far: " + what);
				}
			}
		}
		helper.assertTrue(wrong.isEmpty(), wrong.toString());
		helper.succeed();
	}

	private static ServerPlayer inTheWorld(GameTestHelper helper, double scale) {
		ServerPlayer player = onStone(helper);
		TinySize.setScale(player, scale);
		player.refreshDimensions();
		helper.getLevel().addNewPlayer(player);
		return player;
	}

	private static void leave(GameTestHelper helper, ServerPlayer player) {
		helper.getLevel().removePlayerImmediately(player, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
	}

	/** Which way along x an experience orb this far east of a player starts to move. */
	private static double pull(GameTestHelper helper, ServerPlayer player, double away) {
		var orb = new net.minecraft.world.entity.ExperienceOrb(helper.getLevel(), player.getX() + away, player.getY(), player.getZ(), 1);
		orb.setDeltaMovement(Vec3.ZERO);
		orb.tickCount = 1;
		orb.tick();
		return orb.getDeltaMovement().x;
	}

	@GameTest(structure = EMPTY)
	public static void experienceNoticesYouFromAsFarAsYourSize(GameTestHelper helper) {
		List<String> wrong = new java.util.ArrayList<>();
		for (double scale : new double[] {1.0, TinySize.TINY_SCALE, TinySize.SPECK_SCALE}) {
			ServerPlayer player = inTheWorld(helper, scale);
			if (pull(helper, player, 6.0 * scale) >= 0.0) {
				wrong.add("did not come at " + scale);
			}
			if (pull(helper, player, 10.0 * scale) < 0.0) {
				wrong.add("came from too far at " + scale);
			}
			leave(helper, player);
		}
		ServerPlayer small = inTheWorld(helper, TinySize.TINY_SCALE);
		ServerPlayer big = Testing.survivor(helper, new Vec3(7.5, 3.0, 2.5), Items.AIR);
		helper.getLevel().addNewPlayer(big);
		if (pull(helper, small, 1.0) <= 0.0) {
			wrong.add("someone tiny nearby kept it from someone big");
		}
		leave(helper, small);
		leave(helper, big);
		helper.assertTrue(wrong.isEmpty(), wrong.toString());
		helper.succeed();
	}

	/** Drops a splash potion from a block up, this far east of a player, and returns the health they have left. */
	private static float splash(GameTestHelper helper, ServerPlayer player, Holder<Potion> brew, double beside, ServerPlayer thrower) {
		player.setHealth(player.getMaxHealth());
		player.damageCooldownTime = 0;
		AbstractThrownPotion bottle = new ThrownSplashPotion(
			helper.getLevel(), player.getX() + beside, player.getY() + 1.0, player.getZ(), PotionContents.createItemStack(Items.SPLASH_POTION, brew)
		);
		bottle.setOwner(thrower);
		bottle.setDeltaMovement(0.0, -0.5, 0.0);
		for (int tick = 0; tick < 20 && !bottle.isRemoved(); tick++) {
			bottle.tick();
		}
		helper.assertTrue(bottle.isRemoved(), "the bottle never landed");
		return player.getHealth();
	}

	@GameTest(structure = EMPTY)
	public static void bottlesHurtTheTiny(GameTestHelper helper) {
		helper.setBlock(FLOOR.east(), Blocks.STONE);
		helper.setBlock(FLOOR.east(2), Blocks.STONE);
		ServerPlayer small = inTheWorld(helper, TinySize.TINY_SCALE);
		// Newcomers cannot be hurt for the first three seconds.
		for (int tick = 0; tick < 80; tick++) {
			small.tick();
		}
		float direct = splash(helper, small, Potions.WATER, 0.0, null);
		float missed = splash(helper, small, Potions.WATER, 1.5, null);
		float own = splash(helper, small, Potions.WATER, 0.0, small);
		float harming = splash(helper, small, Potions.HARMING, 0.0, null);
		TinySize.setScale(small, 1.0);
		small.refreshDimensions();
		float big = splash(helper, small, Potions.WATER, 0.0, null);
		leave(helper, small);
		helper.assertValueEqual(direct, 16.0F, "health after a bottle landed on them");
		helper.assertValueEqual(missed, 20.0F, "health after one landed beside them");
		helper.assertValueEqual(own, 20.0F, "health after their own");
		helper.assertValueEqual(harming, 10.0F, "health after a harming potion, bottle and all");
		helper.assertValueEqual(big, 20.0F, "health of someone big");
		helper.succeed();
	}
}
