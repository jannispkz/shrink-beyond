package shrinkbeyond.dev;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BrewingStandBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.LittleStations;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyFurnace;
import shrinkbeyond.play.TinyItem;

/** The little work stations. */
@GameTestNamespace(ShrinkBeyond.ID)
public class StationTests {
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

	/** Puts a little block on the floor, by clicking the floor with it. */
	private static void put(GameTestHelper helper, ServerPlayer player, Item block, int x, int z) {
		Testing.hold(player, block, 1);
		Testing.rightClick(player, Testing.hit(helper, FLOOR, Direction.UP, x + 0.5, 16, z + 0.5));
	}

	private static ItemStack tiny(Item item, int count) {
		return TinyItem.shrink(new ItemStack(item, count));
	}

	/** Opens the little block at this pixel with an empty hand. */
	private static AbstractContainerMenu open(GameTestHelper helper, ServerPlayer player, int x, int y, int z) {
		player.closeContainer();
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		click(helper, player, x, y, z, Direction.UP);
		helper.assertTrue(player.containerMenu != player.inventoryMenu, "nothing opened at " + above(helper, x, y, z));
		return player.containerMenu;
	}

	/** Shift clicks something into the screen, from the first slot of the main inventory. */
	private static void give(ServerPlayer player, AbstractContainerMenu menu, ItemStack stack) {
		player.getInventory().setItem(9, stack);
		menu.quickMoveStack(player, menu.slots.size() - 36);
	}

	private static int experienceAround(GameTestHelper helper) {
		AABB around = new AABB(helper.absolutePos(FLOOR)).inflate(3.0);
		return helper.getLevel().getEntitiesOfClass(ExperienceOrb.class, around).stream().mapToInt(ExperienceOrb::getValue).sum();
	}

	// Long enough for a giant tested next door to tread on it, so these run apart from them.
	@GameTest(structure = EMPTY, maxTicks = 400, environment = "slow")
	public static void tinySmokerCooksFoodTwiceAsFast(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		put(helper, player, Items.SMOKER, 4, 4);
		helper.assertTrue(above(helper, 4, 0, 4).is(Blocks.SMOKER), "a little smoker stands there");
		AbstractContainerMenu menu = open(helper, player, 4, 0, 4);
		helper.assertTrue(menu.getType() == TinyFurnace.SMOKER_MENU.get(), "the smoker screen");
		give(player, menu, tiny(Items.RAW_IRON, 1));
		helper.assertTrue(menu.getSlot(0).getItem().isEmpty(), "ore does not go in a smoker");
		give(player, menu, new ItemStack(Items.BEEF));
		helper.assertTrue(menu.getSlot(0).getItem().isEmpty(), "normal beef does not go in");
		player.getInventory().clearContent();
		give(player, menu, tiny(Items.BEEF, 1));
		give(player, menu, tiny(Items.COAL, 1));
		helper.runAfterDelay(120, () -> {
			ItemStack steak = menu.getSlot(2).getItem();
			helper.assertTrue(ItemStack.matches(steak, tiny(Items.COOKED_BEEF, 1)), "a tiny steak, not " + steak);
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY, maxTicks = 400, environment = "slow")
	public static void tinyBlastFurnaceSmeltsAndGivesExperience(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		put(helper, player, Items.BLAST_FURNACE, 4, 4);
		AbstractContainerMenu menu = open(helper, player, 4, 0, 4);
		helper.assertTrue(menu.getType() == TinyFurnace.BLAST_MENU.get(), "the blast furnace screen");
		give(player, menu, tiny(Items.BEEF, 1));
		helper.assertTrue(menu.getSlot(0).getItem().isEmpty(), "food does not go in a blast furnace");
		player.getInventory().clearContent();
		give(player, menu, tiny(Items.RAW_GOLD, 2));
		give(player, menu, tiny(Items.COAL, 1));
		helper.runAfterDelay(230, () -> {
			helper.assertTrue(ItemStack.matches(menu.getSlot(2).getItem(), tiny(Items.GOLD_INGOT, 2)), "two tiny ingots, not " + menu.getSlot(2).getItem());
			int before = experienceAround(helper);
			menu.quickMoveStack(player, 2);
			// A tiny piece is worth a sixty-fourth of the one a normal ingot is worth, so two are next to nothing.
			helper.assertTrue(experienceAround(helper) - before <= 1, "experience");
			helper.assertValueEqual(Testing.tinyCount(player, Items.GOLD_INGOT), 2, "ingots in the pockets");
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY)
	public static void tinyGrindstoneMendsAndTakesOffEnchantments(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		put(helper, player, Items.GRINDSTONE, 4, 4);
		AbstractContainerMenu menu = open(helper, player, 4, 0, 4);
		helper.assertTrue(menu instanceof GrindstoneMenu && menu.stillValid(player), "the grindstone screen, still open");
		ItemStack sword = tiny(Items.IRON_SWORD, 1);
		sword.enchant(enchantment(helper, Enchantments.SHARPNESS), 2);
		give(player, menu, sword);
		ItemStack plain = menu.getSlot(2).getItem();
		helper.assertTrue(TinyItem.grow(plain).is(Items.IRON_SWORD) && TinyItem.isTiny(plain) && !plain.isEnchanted(), "a plain tiny sword, not " + plain);
		menu.quickMoveStack(player, 2);
		helper.assertTrue(menu.getSlot(0).getItem().isEmpty(), "the enchanted one is gone");

		player.getInventory().clearContent();
		ItemStack book = tiny(Items.ENCHANTED_BOOK, 1);
		EnchantmentHelper.updateEnchantments(book, stored -> stored.set(enchantment(helper, Enchantments.SHARPNESS), 1));
		give(player, menu, book);
		ItemStack empty = menu.getSlot(2).getItem();
		helper.assertTrue(TinyItem.isTiny(empty) && TinyItem.grow(empty).is(Items.BOOK), "a tiny book, not " + empty);
		player.closeContainer();
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void tinyStonecutterCutsTinyStone(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		put(helper, player, Items.STONECUTTER, 4, 4);
		StonecutterMenu menu = (StonecutterMenu) open(helper, player, 4, 0, 4);
		give(player, menu, tiny(Items.STONE, 1));
		helper.assertTrue(menu.getVisibleRecipes().size() > 0, "cuts for tiny stone");
		menu.clickMenuButton(player, 0);
		ItemStack cut = menu.getSlot(1).getItem();
		helper.assertTrue(TinyItem.isTiny(cut), "what comes out is tiny, not " + cut);
		int forStone = menu.getVisibleRecipes().size();
		// Swapping it for another tiny thing gives the cuts of that one.
		menu.getSlot(0).set(tiny(Items.SANDSTONE, 1));
		helper.assertTrue(menu.getVisibleRecipes().entries().stream().allMatch(cuts -> cuts.input().test(new ItemStack(Items.SANDSTONE))), "sandstone cuts, not the " + forStone + " stone ones");
		menu.clickMenuButton(player, 0);
		menu.quickMoveStack(player, 1);
		helper.assertTrue(player.getInventory().getNonEquipmentItems().stream().anyMatch(stack -> TinyItem.isTiny(stack)), "taken");
		player.closeContainer();
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void tinySmithingTableUpgradesAndTrims(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		put(helper, player, Items.SMITHING_TABLE, 4, 4);
		AbstractContainerMenu menu = open(helper, player, 4, 0, 4);
		helper.assertTrue(menu.getType() == LittleStations.SMITHING_MENU.get(), "the smithing screen");
		give(player, menu, tiny(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE, 1));
		give(player, menu, tiny(Items.DIAMOND_PICKAXE, 1));
		give(player, menu, new ItemStack(Items.NETHERITE_INGOT));
		helper.assertTrue(menu.getSlot(3).getItem().isEmpty(), "a normal ingot does not upgrade a tiny pickaxe");
		menu.quickMoveStack(player, 2);
		player.getInventory().clearContent();
		give(player, menu, tiny(Items.NETHERITE_INGOT, 1));
		ItemStack upgraded = menu.getSlot(3).getItem();
		helper.assertTrue(ItemStack.isSameItem(TinyItem.grow(upgraded), new ItemStack(Items.NETHERITE_PICKAXE)) && TinyItem.isTiny(upgraded), "a tiny netherite pickaxe, not " + upgraded);
		helper.assertValueEqual(upgraded.getMaxDamage(), new ItemStack(Items.NETHERITE_PICKAXE).getMaxDamage(), "as strong as netherite");
		menu.quickMoveStack(player, 3);
		helper.assertTrue(menu.getSlot(0).getItem().isEmpty() && menu.getSlot(1).getItem().isEmpty() && menu.getSlot(2).getItem().isEmpty(), "used up");

		player.getInventory().clearContent();
		give(player, menu, tiny(Items.COAST_ARMOR_TRIM_SMITHING_TEMPLATE, 1));
		give(player, menu, tiny(Items.IRON_CHESTPLATE, 1));
		give(player, menu, tiny(Items.GOLD_INGOT, 1));
		ItemStack trimmed = menu.getSlot(3).getItem();
		helper.assertTrue(TinyItem.isTiny(trimmed) && trimmed.has(DataComponents.TRIM), "a trimmed tiny chestplate, not " + trimmed);
		player.closeContainer();
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void bigCartographyTableIsTooBig(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		helper.setBlock(FLOOR.above(), Blocks.CARTOGRAPHY_TABLE);
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		Testing.rightClick(player, Testing.hit(helper, FLOOR.above(), Direction.UP, 4.5, 16, 4.5));
		helper.assertTrue(player.containerMenu == player.inventoryMenu, "it does not open for someone tiny");
		helper.succeed();
	}

	/** A little enchanting table at 8 8, with this many little bookshelves two pixels away. */
	private static ServerPlayer atEnchantingTable(GameTestHelper helper, int bookshelves) {
		ServerPlayer player = onStone(helper);
		Testing.move(helper, player, Testing.pixel(FLOOR.above(), 8.5, 0, 13.5));
		put(helper, player, Items.ENCHANTING_TABLE, 8, 8);
		for (int i = 0; i < bookshelves; i++) {
			put(helper, player, Items.BOOKSHELF, 6 + i, 6);
		}
		player.experienceLevel = 40;
		return player;
	}

	@GameTest(structure = EMPTY)
	public static void tinyEnchantingTableEnchantsTinyThings(GameTestHelper helper) {
		ServerPlayer player = atEnchantingTable(helper, 0);
		helper.assertTrue(above(helper, 8, 0, 8).is(Blocks.ENCHANTING_TABLE), "a little table stands there");
		EnchantmentMenu menu = (EnchantmentMenu) open(helper, player, 8, 0, 8);
		helper.assertTrue(menu.getType() == LittleStations.ENCHANTING_MENU.get(), "the enchanting screen");
		give(player, menu, tiny(Items.IRON_SWORD, 1));
		helper.assertTrue(menu.costs[0] > 0 && menu.costs[2] > 0 && menu.costs[2] <= 8, "weak offers without bookshelves: " + Arrays.toString(menu.costs));
		give(player, menu, new ItemStack(Items.LAPIS_LAZULI, 3));
		helper.assertValueEqual(menu.getGoldCount(), 0, "normal lapis does not count for a tiny sword");
		helper.assertFalse(menu.clickMenuButton(player, 0), "so nothing happens");
		menu.quickMoveStack(player, 1);
		player.getInventory().clearContent();
		give(player, menu, tiny(Items.LAPIS_LAZULI, 3));
		helper.assertValueEqual(menu.getGoldCount(), 3, "tiny lapis");
		helper.assertTrue(menu.clickMenuButton(player, 0), "enchants");
		ItemStack sword = menu.getSlot(0).getItem();
		helper.assertTrue(TinyItem.isTiny(sword) && TinyItem.grow(sword).is(Items.IRON_SWORD) && sword.isEnchanted(), "an enchanted tiny sword, not " + sword);
		helper.assertValueEqual(menu.getSlot(1).getItem().getCount(), 2, "lapis left");
		helper.assertValueEqual(player.experienceLevel, 39, "levels left");
		helper.assertTrue(menu.costs[0] == 0, "nothing more to offer");
		player.closeContainer();
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void littleBookshelvesCount(GameTestHelper helper) {
		ServerPlayer player = atEnchantingTable(helper, 5);
		EnchantmentMenu menu = (EnchantmentMenu) open(helper, player, 8, 0, 8);
		give(player, menu, tiny(Items.IRON_SWORD, 1));
		// The best offer is at least twice what the bookshelves are worth, which is two each here as on a big table.
		helper.assertTrue(menu.costs[2] >= 20, "strong offers with five little bookshelves: " + Arrays.toString(menu.costs));
		player.closeContainer();
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void tinyBooksAreEnchantedAndGoOnTinyThings(GameTestHelper helper) {
		ServerPlayer player = atEnchantingTable(helper, 0);
		EnchantmentMenu menu = (EnchantmentMenu) open(helper, player, 8, 0, 8);
		give(player, menu, tiny(Items.BOOK, 1));
		helper.assertTrue(menu.costs[0] > 0, "offers for a tiny book: " + Arrays.toString(menu.costs));
		give(player, menu, tiny(Items.LAPIS_LAZULI, 1));
		helper.assertTrue(menu.clickMenuButton(player, 0), "enchants");
		ItemStack book = menu.getSlot(0).getItem();
		helper.assertTrue(TinyItem.isTiny(book) && TinyItem.grow(book).is(Items.ENCHANTED_BOOK) && book.hasFoil() && !book.isEnchanted(), "a tiny enchanted book, not " + book.getComponents());
		player.closeContainer();

		put(helper, player, Items.ANVIL, 11, 11);
		AbstractContainerMenu anvil = open(helper, player, 11, 0, 11);
		player.getInventory().clearContent();
		ItemStack sharp = tiny(Items.ENCHANTED_BOOK, 1);
		EnchantmentHelper.updateEnchantments(sharp, stored -> stored.set(enchantment(helper, Enchantments.SHARPNESS), 3));
		anvil.getSlot(0).set(tiny(Items.IRON_SWORD, 1));
		anvil.getSlot(1).set(sharp.copy());
		ItemStack result = anvil.getSlot(2).getItem();
		helper.assertTrue(TinyItem.isTiny(result) && result.getEnchantments().getLevel(enchantment(helper, Enchantments.SHARPNESS)) == 3, "a sharp tiny sword, not " + result);
		anvil.getSlot(0).set(new ItemStack(Items.IRON_SWORD));
		helper.assertTrue(anvil.getSlot(2).getItem().isEmpty(), "a tiny book does not go on a normal sword");
		anvil.getSlot(0).set(tiny(Items.IRON_PICKAXE, 1));
		helper.assertTrue(anvil.getSlot(2).getItem().isEmpty(), "sharpness does not go on a pickaxe");
		anvil.getSlot(0).set(sharp.copy());
		ItemStack both = anvil.getSlot(2).getItem();
		helper.assertTrue(TinyItem.isTiny(both) && EnchantmentHelper.getEnchantmentsForCrafting(both).getLevel(enchantment(helper, Enchantments.SHARPNESS)) == 4, "two books make a better one, not " + both);
		anvil.getSlot(0).set(ItemStack.EMPTY);
		anvil.getSlot(1).set(ItemStack.EMPTY);
		player.closeContainer();
		helper.succeed();
	}

	private static ItemStack potion(Holder<Potion> potion) {
		return TinyItem.shrink(PotionContents.createItemStack(Items.POTION, potion));
	}

	private static boolean holds(ItemStack stack, Holder<Potion> potion) {
		return TinyItem.isTiny(stack) && stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(potion);
	}

	@GameTest(structure = EMPTY, maxTicks = 600, environment = "slow")
	public static void tinyBrewingStandBrews(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		put(helper, player, Items.BREWING_STAND, 4, 4);
		helper.assertTrue(above(helper, 4, 0, 4).is(Blocks.BREWING_STAND), "a little brewing stand");
		AbstractContainerMenu menu = open(helper, player, 4, 0, 4);
		helper.assertTrue(menu.getType() == LittleStations.BREWING_MENU.get(), "the brewing screen");
		give(player, menu, PotionContents.createItemStack(Items.POTION, Potions.WATER));
		helper.assertTrue(menu.getSlot(0).getItem().isEmpty(), "a normal bottle does not go in");
		player.getInventory().clearContent();
		give(player, menu, potion(Potions.WATER));
		give(player, menu, potion(Potions.AWKWARD));
		give(player, menu, tiny(Items.BLAZE_POWDER, 2));
		give(player, menu, tiny(Items.NETHER_WART, 1));
		helper.assertTrue(!menu.getSlot(3).getItem().isEmpty() && !menu.getSlot(4).getItem().isEmpty(), "wart and powder");
		helper.runAfterDelay(20, () -> helper.assertTrue(above(helper, 4, 0, 4).getValue(BrewingStandBlock.HAS_BOTTLE[1]), "the bottles show"));
		helper.runAfterDelay(430, () -> {
			helper.assertTrue(holds(menu.getSlot(0).getItem(), Potions.AWKWARD), "an awkward potion, not " + menu.getSlot(0).getItem().getComponents());
			helper.assertTrue(holds(menu.getSlot(1).getItem(), Potions.AWKWARD), "the other bottle stays what it was");
			helper.assertTrue(menu.getSlot(3).getItem().isEmpty(), "the wart is used up");
			helper.assertValueEqual(menu.getSlot(4).getItem().getCount(), 1, "powder left");
			helper.assertFalse(Testing.hasAdvancement(player, "nether/brew_potion"), "an advancement for nothing");
			menu.clicked(0, 0, ContainerInput.QUICK_MOVE, player);
			helper.assertTrue(Testing.hasAdvancement(player, "nether/brew_potion"), "no advancement for the first potion");
			helper.assertTrue(menu.getSlot(0).getItem().isEmpty() && player.getInventory().getNonEquipmentItems().stream().filter(stack -> holds(stack, Potions.AWKWARD)).count() == 1, "one potion taken");
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
			PixelActions.remove(player, new PixelRegion(helper.absolutePos(FLOOR.above()), PixelGrid.index(4, 0, 4), 1));
			helper.assertValueEqual(Testing.tinyCount(player, Items.BLAZE_POWDER), 1, "powder spills out");
			helper.assertValueEqual(Testing.tinyCount(player, Items.BREWING_STAND), 1, "the stand");
			helper.succeed();
		});
	}

	// Long enough for the hopper to pass its things on.
	@GameTest(structure = EMPTY, maxTicks = 200, environment = "slow")
	public static void littleHopperFeedsBrewingStand(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		put(helper, player, Items.BREWING_STAND, 4, 4);
		BlockPos block = helper.absolutePos(FLOOR.above());
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		BlockPos stand = new PixelRegion(block, PixelGrid.index(4, 0, 4), 1).first();
		pixels.set(stand.above(), Pixel.built(Blocks.HOPPER.defaultBlockState()));
		pixels.write();
		PixelBlockEntity entity = (PixelBlockEntity) helper.getLevel().getBlockEntity(block);
		entity.container(PixelGrid.index(4, 1, 4)).addItem(tiny(Items.NETHER_WART, 1));
		AbstractContainerMenu menu = open(helper, player, 4, 0, 4);
		helper.succeedWhen(() -> helper.assertTrue(!menu.getSlot(3).getItem().isEmpty(), "the wart went in from above"));
	}

	/** Holds this tiny thing and clicks the top of the pixel with it. */
	private static ItemStack useOn(GameTestHelper helper, ServerPlayer player, ItemStack tiny, int x, int y, int z) {
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny);
		click(helper, player, x, y, z, Direction.UP);
		return player.getMainHandItem();
	}

	private static PixelBlockEntity pixelsAbove(GameTestHelper helper) {
		return (PixelBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(FLOOR.above()));
	}

	@GameTest(structure = EMPTY, maxTicks = 800, environment = "slow")
	public static void tinyFoodCooksOnLittleCampfire(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		put(helper, player, Items.CAMPFIRE, 4, 4);
		helper.assertTrue(above(helper, 4, 0, 4).is(Blocks.CAMPFIRE) && above(helper, 4, 0, 4).getValue(CampfireBlock.LIT), "a burning little campfire");
		int index = PixelGrid.index(4, 0, 4);
		useOn(helper, player, new ItemStack(Items.BEEF), 4, 0, 4);
		helper.assertTrue(pixelsAbove(helper).stations().foodOn(index).stream().allMatch(ItemStack::isEmpty), "a normal steak does not fit");
		ItemStack left = useOn(helper, player, tiny(Items.BEEF, 2), 4, 0, 4);
		helper.assertValueEqual(left.getCount(), 1, "beef left in hand");
		// A potato is also something you plant, and still goes on the fire.
		useOn(helper, player, tiny(Items.POTATO, 1), 4, 0, 4);
		helper.assertValueEqual((int) pixelsAbove(helper).stations().foodOn(index).stream().filter(food -> !food.isEmpty()).count(), 2, "things on the fire");
		helper.assertTrue(pixelsAbove(helper).getUpdateTag(helper.getLevel().registryAccess()).toString().contains("shrinkbeyond:tiny"), "players are told what is on it");
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		helper.runAfterDelay(620, () -> {
			helper.assertTrue(pixelsAbove(helper).stations().foodOn(index).stream().allMatch(ItemStack::isEmpty), "it came off");
			helper.assertValueEqual(Testing.tinyCount(player, Items.COOKED_BEEF), 1, "cooked beef");
			helper.assertValueEqual(Testing.tinyCount(player, Items.BAKED_POTATO), 1, "baked potato");
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY, maxTicks = 200, environment = "slow")
	public static void littleComposterGivesTinyBoneMeal(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		put(helper, player, Items.COMPOSTER, 4, 4);
		useOn(helper, player, new ItemStack(Items.PUMPKIN_PIE), 4, 0, 4);
		helper.assertValueEqual(above(helper, 4, 0, 4).getValue(ComposterBlock.LEVEL), 0, "a normal pie does not go in");
		// Pie always counts.
		useOn(helper, player, tiny(Items.PUMPKIN_PIE, 9), 4, 0, 4);
		for (int i = 1; i < 7; i++) {
			click(helper, player, 4, 0, 4, Direction.UP);
		}
		helper.assertValueEqual(above(helper, 4, 0, 4).getValue(ComposterBlock.LEVEL), 7, "full");
		helper.assertValueEqual(player.getMainHandItem().getCount(), 2, "pies left");
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertValueEqual(above(helper, 4, 0, 4).getValue(ComposterBlock.LEVEL), 8, "ready"))
			.thenExecute(() -> {
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				click(helper, player, 4, 0, 4, Direction.UP);
				helper.assertValueEqual(above(helper, 4, 0, 4).getValue(ComposterBlock.LEVEL), 0, "emptied");
				helper.assertValueEqual(Testing.tinyCount(player, Items.BONE_MEAL), 1, "tiny bone meal");
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = 200, environment = "slow")
	public static void littleHoppersWorkLittleComposter(GameTestHelper helper) {
		onStone(helper);
		BlockPos block = helper.absolutePos(FLOOR.above());
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		BlockPos corner = new PixelRegion(block, 0, 1).first();
		// A hopper over an empty one, and one under a ready one.
		pixels.set(corner.offset(4, 0, 4), Pixel.built(Blocks.COMPOSTER.defaultBlockState()));
		pixels.set(corner.offset(4, 1, 4), Pixel.built(Blocks.HOPPER.defaultBlockState()));
		pixels.set(corner.offset(8, 0, 8), Pixel.built(Blocks.HOPPER.defaultBlockState()));
		pixels.set(corner.offset(8, 1, 8), Pixel.built(Blocks.COMPOSTER.defaultBlockState().setValue(ComposterBlock.LEVEL, 8)));
		pixels.write();
		pixelsAbove(helper).container(PixelGrid.index(4, 1, 4)).addItem(tiny(Items.PUMPKIN_PIE, 1));
		helper.succeedWhen(() -> {
			helper.assertValueEqual(above(helper, 4, 0, 4).getValue(ComposterBlock.LEVEL), 1, "the pie went in");
			helper.assertValueEqual(above(helper, 8, 1, 8).getValue(ComposterBlock.LEVEL), 0, "the bone meal came out");
			helper.assertTrue(pixelsAbove(helper).container(PixelGrid.index(8, 0, 8)).hasAnyMatching(stack -> ItemStack.matches(stack, tiny(Items.BONE_MEAL, 1))), "into the hopper");
		});
	}

	@GameTest(structure = EMPTY)
	public static void littleCauldronHoldsTinyBuckets(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		put(helper, player, Items.CAULDRON, 4, 4);
		ItemStack hand = useOn(helper, player, tiny(Items.WATER_BUCKET, 1), 4, 0, 4);
		helper.assertTrue(above(helper, 4, 0, 4).is(Blocks.WATER_CAULDRON) && ItemStack.matches(hand, tiny(Items.BUCKET, 1)), "filled with a bucket: " + above(helper, 4, 0, 4) + " " + hand);
		hand = useOn(helper, player, tiny(Items.GLASS_BOTTLE, 1), 4, 0, 4);
		helper.assertTrue(holds(hand, Potions.WATER) && above(helper, 4, 0, 4).getValue(LayeredCauldronBlock.LEVEL) == 2, "a bottle of it: " + hand);
		hand = useOn(helper, player, tiny(Items.BUCKET, 1), 4, 0, 4);
		helper.assertTrue(ItemStack.matches(hand, tiny(Items.BUCKET, 1)), "not a full bucket left");
		hand = useOn(helper, player, potion(Potions.WATER), 4, 0, 4);
		helper.assertTrue(ItemStack.matches(hand, tiny(Items.GLASS_BOTTLE, 1)) && above(helper, 4, 0, 4).getValue(LayeredCauldronBlock.LEVEL) == 3, "poured back: " + hand);

		ItemStack dyed = tiny(Items.LEATHER_HELMET, 1);
		dyed.set(DataComponents.DYED_COLOR, new DyedItemColor(0xFF0000));
		hand = useOn(helper, player, dyed, 4, 0, 4);
		helper.assertTrue(!hand.has(DataComponents.DYED_COLOR) && above(helper, 4, 0, 4).getValue(LayeredCauldronBlock.LEVEL) == 2, "washed");
		hand = useOn(helper, player, potion(Potions.WATER), 4, 0, 4);

		hand = useOn(helper, player, tiny(Items.BUCKET, 1), 4, 0, 4);
		helper.assertTrue(ItemStack.matches(hand, tiny(Items.WATER_BUCKET, 1)) && above(helper, 4, 0, 4).is(Blocks.CAULDRON), "scooped out: " + hand);
		useOn(helper, player, tiny(Items.LAVA_BUCKET, 1), 4, 0, 4);
		helper.assertTrue(above(helper, 4, 0, 4).is(Blocks.LAVA_CAULDRON), "lava");
		hand = useOn(helper, player, tiny(Items.BUCKET, 1), 4, 0, 4);
		helper.assertTrue(ItemStack.matches(hand, tiny(Items.LAVA_BUCKET, 1)), "lava back: " + hand);
		useOn(helper, player, tiny(Items.POWDER_SNOW_BUCKET, 1), 4, 0, 4);
		helper.assertTrue(above(helper, 4, 0, 4).is(Blocks.POWDER_SNOW_CAULDRON), "powder snow: " + above(helper, 4, 0, 4));
		hand = useOn(helper, player, tiny(Items.BUCKET, 1), 4, 0, 4);
		helper.assertTrue(ItemStack.matches(hand, tiny(Items.POWDER_SNOW_BUCKET, 1)), "snow back: " + hand);

		useOn(helper, player, tiny(Items.WATER_BUCKET, 1), 4, 0, 4);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
		PixelActions.remove(player, new PixelRegion(helper.absolutePos(FLOOR.above()), PixelGrid.index(4, 0, 4), 1));
		helper.assertValueEqual(Testing.tinyCount(player, Items.CAULDRON), 1, "the cauldron comes back");
		helper.succeed();
	}

	private static Holder<Enchantment> enchantment(GameTestHelper helper, ResourceKey<Enchantment> key) {
		return helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
	}
}
