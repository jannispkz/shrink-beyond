package shrinkbeyond.dev;

import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundOpenBookPacket;
import net.minecraft.network.protocol.game.ServerboundEditBookPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.animal.armadillo.Armadillo;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinySize;

/** What a tiny player wears, fights with, crafts from the recipe book, and the tiny things that have a use of their own. */
@GameTestNamespace(ShrinkBeyond.ID)
public class GearTests {
	private static final String EMPTY = Testing.EMPTY;
	/** Where a player sees their armour, helmet first, in the inventory screen. */
	private static final int HELMET_SLOT = 5;
	private static final int CHEST_SLOT = 6;
	private static final int FIRST_HOTBAR_SLOT = 36;

	private static ServerPlayer player(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
		ServerPlayer player = Testing.tiny(helper, new Vec3(2.5, 2.0, 2.1), Items.AIR);
		player.setYRot(0.0F);
		player.setYHeadRot(0.0F);
		return player;
	}

	private static ItemStack tiny(Item item) {
		return TinyItem.shrink(new ItemStack(item));
	}

	private static void use(ServerPlayer player) {
		player.gameMode.useItem(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
	}

	private static boolean carries(ServerPlayer player, Item item) {
		return player.getInventory().getNonEquipmentItems().stream().anyMatch(stack -> stack.is(item));
	}

	// Gear

	@GameTest(structure = EMPTY)
	public static void normalArmourComesOffTheTiny(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
		player.setItemSlot(EquipmentSlot.FEET, tiny(Items.IRON_BOOTS));
		player.doTick();
		helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && player.getItemBySlot(EquipmentSlot.CHEST).isEmpty(), "still dressed");
		helper.assertTrue(carries(player, Items.IRON_HELMET) && carries(player, Items.ELYTRA), "not in the pockets");
		helper.assertTrue(TinyItem.isTiny(player.getItemBySlot(EquipmentSlot.FEET)), "the tiny boots came off too");
		ServerPlayer big = Testing.survivor(helper, new Vec3(1.5, 2.0, 1.5), Items.AIR);
		big.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		big.doTick();
		helper.assertTrue(big.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET), "someone big lost their helmet");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void normalArmourCannotBePutOnWhileTiny(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		for (Item item : List.of(Items.IRON_HELMET, Items.ELYTRA)) {
			player.getInventory().setItem(0, new ItemStack(item));
			use(player);
			// Shift click
			player.inventoryMenu.clicked(FIRST_HOTBAR_SLOT, 0, ContainerInput.QUICK_MOVE, player);
			helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && player.getItemBySlot(EquipmentSlot.CHEST).isEmpty(), "put on " + item);
			// Picked up and put down on its slot
			player.inventoryMenu.setCarried(new ItemStack(item));
			player.inventoryMenu.clicked(item == Items.ELYTRA ? CHEST_SLOT : HELMET_SLOT, 0, ContainerInput.PICKUP, player);
			helper.assertTrue(player.inventoryMenu.getCarried().is(item), "clicked on " + item);
			player.inventoryMenu.setCarried(ItemStack.EMPTY);
			helper.assertFalse(player.canEquipWithDispenser(new ItemStack(item)), "a dispenser could dress them");
			player.getInventory().clearContent();
		}
		player.inventoryMenu.setCarried(tiny(Items.IRON_HELMET));
		player.inventoryMenu.clicked(HELMET_SLOT, 0, ContainerInput.PICKUP, player);
		helper.assertTrue(TinyItem.isTiny(player.getItemBySlot(EquipmentSlot.HEAD)), "the tiny helmet does not go on");
		helper.succeed();
	}

	/** Where armour was heard going on. */
	private static final List<Vec3> PUT_ON = new CopyOnWriteArrayList<>();

	static {
		PlayLevelSoundEvent.AtPosition.BUS.addListener(Priority.LOWEST, event -> {
			if (event.getSound() != null && event.getSound().value() == SoundEvents.ARMOR_EQUIP_IRON.value()) {
				PUT_ON.add(event.getPosition());
			}
		});
	}

	@GameTest(structure = EMPTY)
	public static void puttingOnTinyArmourIsHeard(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.doTick();
		player.getInventory().setItem(0, tiny(Items.IRON_HELMET));
		use(player);
		helper.assertTrue(TinyItem.isTiny(player.getItemBySlot(EquipmentSlot.HEAD)), "not put on");
		helper.assertTrue(PUT_ON.contains(player.position()), "no sound");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aTinyShieldGoesToTheOtherHandWithAShiftClick(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.getInventory().setItem(0, tiny(Items.SHIELD));
		player.inventoryMenu.clicked(FIRST_HOTBAR_SLOT, 0, ContainerInput.QUICK_MOVE, player);
		helper.assertTrue(TinyItem.grow(player.getOffhandItem()).is(Items.SHIELD) && player.getInventory().getItem(0).isEmpty(), "not in the other hand");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void respawningTakesTinyArmourOff(GameTestHelper helper) {
		// What keepInventory leaves a player with once they are back at normal size.
		ServerPlayer back = Testing.survivor(helper, new Vec3(2.5, 2.0, 2.5), Items.AIR);
		back.setItemSlot(EquipmentSlot.CHEST, tiny(Items.ELYTRA));
		back.setItemSlot(EquipmentSlot.LEGS, tiny(Items.IRON_LEGGINGS));
		back.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		ForgeEventFactory.firePlayerRespawnEvent(back, false);
		helper.assertTrue(back.getItemBySlot(EquipmentSlot.CHEST).isEmpty() && back.getItemBySlot(EquipmentSlot.LEGS).isEmpty(), "still wearing tiny things");
		helper.assertTrue(back.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET), "the normal helmet came off");
		helper.assertValueEqual(back.getInventory().getNonEquipmentItems().stream().filter(TinyItem::isTiny).count(), 2L, "tiny things in the pockets");
		helper.succeed();
	}

	/** A cow's health after a tiny player hits it once, fully wound up, with this in their hand. */
	private static float hit(GameTestHelper helper, ServerPlayer player, ItemStack weapon, boolean smash) {
		Cow cow = helper.spawnWithNoFreeWill(EntityTypes.COW, new Vec3(2.5, 2.0, 3.0));
		player.setItemInHand(InteractionHand.MAIN_HAND, weapon);
		Testing.move(helper, player, new Vec3(2.5, 2.0, 2.4));
		for (int i = 0; i < 40; i++) {
			player.doTick();
		}
		player.setOnGround(!smash);
		player.fallDistance = smash ? 6.0F : 0.0F;
		player.attack(cow);
		float left = cow.getHealth();
		cow.discard();
		return left;
	}

	@GameTest(structure = EMPTY)
	public static void normalWeaponsHitAsHardAsEver(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		float fist = hit(helper, player, ItemStack.EMPTY, false);
		ItemStack sword = new ItemStack(Items.NETHERITE_SWORD);
		sword.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), 5);
		helper.assertTrue(hit(helper, player, sword.copy(), false) < fist, "a sword should beat a fist");
		helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 1, "wear on the sword");
		helper.assertTrue(hit(helper, player, new ItemStack(Items.NETHERITE_AXE), false) < fist, "an axe should beat a fist");
		helper.assertTrue(hit(helper, player, TinyItem.shrink(sword), false) < fist, "and a tiny sword as well");

		// Something their own size gets all of it.
		Spider spider = helper.spawnWithNoFreeWill(EntityTypes.SPIDER, new Vec3(2.5, 2.0, 2.5));
		TinySize.setScale(spider, TinySize.TINY_SCALE);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
		for (int i = 0; i < 40; i++) {
			player.doTick();
		}
		player.setOnGround(true);
		player.fallDistance = 0.0F;
		player.attack(spider);
		float took = spider.getMaxHealth() - spider.getHealth();
		helper.assertTrue(took > 6.9F, "a diamond sword took only " + took + " from a tiny spider");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void normalShieldsStayDown(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHIELD));
		use(player);
		helper.assertFalse(player.isUsingItem(), "raised a normal shield");
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.SHIELD));
		use(player);
		helper.assertTrue(player.isUsingItem(), "the tiny shield should come up");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void anAxeOnlyStopsTheShield(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		// Nobody can be hurt just after arriving.
		for (int i = 0; i < 70; i++) {
			player.tick();
		}
		Testing.move(helper, player, new Vec3(2.5, 2.0, 2.1));
		Zombie zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, new Vec3(2.5, 2.0, 2.2));
		// A blow from someone bigger would go straight past the shield.
		zombie.getAttribute(Attributes.SCALE).setBaseValue(TinySize.TINY_SCALE);
		zombie.refreshDimensions();
		zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.SHIELD));
		use(player);
		for (int i = 0; i < 10; i++) {
			player.doTick();
		}
		helper.assertTrue(player.isBlocking(), "not blocking");
		zombie.doHurtTarget(helper.getLevel(), player);
		helper.assertFalse(player.isUsingItem(), "the axe did not knock the shield down");
		helper.assertFalse(player.getCooldowns().isOnCooldown(tiny(Items.APPLE)), "every tiny thing has to wait");
		use(player);
		helper.assertFalse(player.isUsingItem(), "the shield came straight back up");
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.BOW));
		player.getInventory().add(tiny(Items.ARROW));
		use(player);
		helper.assertTrue(player.isUsingItem(), "a tiny bow has to wait as well");
		helper.succeed();
	}

	// Recipe book

	private static ServerPlayer crafter(GameTestHelper helper, int tinyPlanks, int normalPlanks) {
		ServerPlayer player = player(helper);
		if (tinyPlanks > 0) {
			player.getInventory().setItem(1, TinyItem.shrink(new ItemStack(Items.OAK_PLANKS, tinyPlanks)));
		}
		if (normalPlanks > 0) {
			player.getInventory().setItem(2, new ItemStack(Items.OAK_PLANKS, normalPlanks));
		}
		RecipeHolder<?> table = helper.getLevel().recipeAccess().byKey(Testing.recipe("crafting_table")).orElseThrow();
		player.getRecipeBook().add(table.id());
		player.inventoryMenu.handlePlacement(false, false, table, helper.getLevel(), player.getInventory());
		return player;
	}

	private static int planks(ServerPlayer player, int slot) {
		return player.getInventory().getItem(slot).getCount();
	}

	@GameTest(structure = EMPTY)
	public static void theRecipeBookKeepsTheSizesApart(GameTestHelper helper) {
		ServerPlayer both = crafter(helper, 4, 4);
		helper.assertTrue(TinyItem.isTiny(both.inventoryMenu.getSlot(0).getItem()), "tiny things first");
		helper.assertValueEqual(planks(both, 2), 4, "normal planks left");

		ServerPlayer normal = crafter(helper, 2, 4);
		ItemStack made = normal.inventoryMenu.getSlot(0).getItem();
		helper.assertTrue(made.is(Items.CRAFTING_TABLE), "a normal table from the normal planks, not " + made);
		helper.assertValueEqual(planks(normal, 1), 2, "tiny planks left");

		ServerPlayer neither = crafter(helper, 2, 2);
		helper.assertTrue(neither.inventoryMenu.getSlot(0).getItem().isEmpty(), "made out of both sizes");
		helper.assertValueEqual(planks(neither, 1), 2, "tiny planks left");
		helper.assertValueEqual(planks(neither, 2), 2, "normal planks left");
		helper.succeed();
	}

	// Items

	private static boolean wasShownABook(ServerPlayer player) {
		return ((EmbeddedChannel) player.connection.getConnection().channel()).outboundMessages().stream()
			.anyMatch(ClientboundOpenBookPacket.class::isInstance);
	}

	@GameTest(structure = EMPTY)
	public static void tinyBooksAreReadWrittenAndSigned(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		ItemStack story = new ItemStack(Items.WRITTEN_BOOK);
		story.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough("Story"), "tester", 0, List.of(), true));
		player.getInventory().setItem(0, TinyItem.shrink(story));
		use(player);
		helper.assertTrue(wasShownABook(player), "a tiny written book does not open");

		player.getInventory().setItem(0, tiny(Items.WRITABLE_BOOK));
		player.connection.handleEditBook(new ServerboundEditBookPacket(0, List.of("small words"), Optional.empty()));
		helper.startSequence()
			.thenWaitUntil(() -> {
				ItemStack book = player.getInventory().getItem(0);
				var content = book.get(DataComponents.WRITABLE_BOOK_CONTENT);
				helper.assertTrue(content != null && content.pages().size() == 1, "nothing written in " + book);
			})
			.thenExecute(() -> player.connection.handleEditBook(new ServerboundEditBookPacket(0, List.of("small words"), Optional.of("Small"))))
			.thenWaitUntil(() -> {
				ItemStack book = player.getInventory().getItem(0);
				helper.assertTrue(TinyItem.isTiny(book) && TinyItem.grow(book).is(Items.WRITTEN_BOOK), "not a tiny signed book: " + book);
				helper.assertTrue(book.has(DataComponents.WRITTEN_BOOK_CONTENT) && !book.has(DataComponents.WRITABLE_BOOK_CONTENT), "pages lost");
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = 400)
	public static void tinyBrushesUncover(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		BlockPos sand = new BlockPos(2, 1, 2);
		// It falls like sand with nothing under it.
		helper.setBlock(sand.below(), Blocks.STONE);
		helper.setBlock(sand, Blocks.SUSPICIOUS_SAND);
		helper.getBlockEntity(sand, BrushableBlockEntity.class).setLootTable(BuiltInLootTables.DESERT_PYRAMID_ARCHAEOLOGY, 1L);
		Testing.move(helper, player, new Vec3(2.5, 2.0, 2.5));
		player.setXRot(90.0F);
		player.xRotO = 90.0F;
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.BRUSH));
		Testing.rightClick(player, Testing.hit(helper, sand, Direction.UP, 8, 16, 8));
		helper.assertTrue(player.isUsingItem(), "not brushing");
		helper.onEachTick(player::doTick);
		helper.succeedWhen(() -> {
			helper.assertBlockPresent(Blocks.SAND, sand);
			helper.assertTrue(player.getMainHandItem().getDamageValue() > 0, "no wear on the brush");
		});
	}

	@GameTest(structure = EMPTY)
	public static void tinyBrushesGetTinyScutes(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		Armadillo armadillo = helper.spawnWithNoFreeWill(EntityTypes.ARMADILLO, new Vec3(2.5, 2.0, 2.8));
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.BRUSH));
		player.interactOn(armadillo, InteractionHand.MAIN_HAND, Vec3.ZERO);
		List<ItemEntity> drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(new BlockPos(2, 2, 2))).inflate(2.0));
		helper.assertTrue(drops.size() == 1 && TinyItem.isTiny(drops.get(0).getItem()) && TinyItem.grow(drops.get(0).getItem()).is(Items.ARMADILLO_SCUTE), "got " + drops);
		helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 1, "wear on the brush");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void tinyDyeIsEnoughForATinyAnimal(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		Sheep big = helper.spawnWithNoFreeWill(EntityTypes.SHEEP, new Vec3(1.5, 2.0, 3.0));
		Sheep small = helper.spawnWithNoFreeWill(EntityTypes.SHEEP, new Vec3(2.5, 2.0, 3.0));
		big.setColor(DyeColor.WHITE);
		small.setColor(DyeColor.WHITE);
		TinyAnimals.shrink(small);
		player.setItemInHand(InteractionHand.MAIN_HAND, TinyItem.shrink(new ItemStack(Items.DYE.pick(DyeColor.RED), 4)));
		player.interactOn(big, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(big.getColor() == DyeColor.WHITE && player.getMainHandItem().getCount() == 4, "a tiny dye coloured a big sheep");
		player.interactOn(small, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(small.getColor() == DyeColor.RED && player.getMainHandItem().getCount() == 3, "the tiny sheep stayed " + small.getColor());

		Wolf wolf = helper.spawnWithNoFreeWill(EntityTypes.WOLF, new Vec3(3.5, 2.0, 3.0));
		wolf.tame(player);
		TinyAnimals.shrink(wolf);
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.DYE.pick(DyeColor.BLUE)));
		player.interactOn(wolf, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(wolf.getCollarColor() == DyeColor.BLUE && player.getMainHandItem().isEmpty(), "the collar stayed " + wolf.getCollarColor());
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void tinyTotemsSaveTheTiny(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		for (int i = 0; i < 70; i++) {
			player.tick();
		}
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.TOTEM_OF_UNDYING));
		player.hurt(player.damageSources().magic(), 1000.0F);
		helper.assertTrue(player.isAlive() && player.getHealth() == 1.0F, "died holding a tiny totem");
		helper.assertTrue(player.getMainHandItem().isEmpty(), "the totem was not used up");
		helper.assertTrue(Testing.hasAdvancement(player, "adventure/totem_of_undying"), "no advancement");
		ServerPlayer big = Testing.survivor(helper, new Vec3(1.5, 2.0, 1.5), Items.AIR);
		for (int i = 0; i < 70; i++) {
			big.tick();
		}
		big.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.TOTEM_OF_UNDYING));
		big.hurt(big.damageSources().magic(), 1000.0F);
		helper.assertFalse(big.isAlive(), "a tiny totem saved someone big");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void tinyGoldAndTurtleShellsWork(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		helper.assertFalse(PiglinAi.isWearingSafeArmor(player), "wearing nothing");
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.GOLDEN_BOOTS));
		use(player);
		helper.assertTrue(PiglinAi.isWearingSafeArmor(player), "piglins do not see the tiny gold");
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.TURTLE_HELMET));
		use(player);
		player.doTick();
		helper.assertTrue(player.hasEffect(MobEffects.WATER_BREATHING), "no breath from a tiny turtle shell");
		helper.succeed();
	}
}
