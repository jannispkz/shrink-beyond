package shrinkbeyond.dev;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.cow.MushroomCow;
import net.minecraft.world.entity.animal.golem.SnowGolem;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BannerPatterns;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.giant.GiantContent;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyFurnace;
import shrinkbeyond.play.TinyItem;

/** How tiny players come by tiny things, and what some of them do. */
@GameTestNamespace(ShrinkBeyond.ID)
public class SupplyTests {
	private static final String EMPTY = Testing.EMPTY;
	private static final BlockPos FLOOR = new BlockPos(2, 2, 2);

	private static ServerPlayer onStone(GameTestHelper helper) {
		helper.setBlock(FLOOR, Blocks.STONE);
		return Testing.tiny(helper, Vec3.atBottomCenterOf(FLOOR.above()), Items.AIR);
	}

	private static ItemStack tiny(Item item, int count) {
		return TinyItem.shrink(new ItemStack(item, count));
	}

	/** One pixel in the space above the floor. */
	private static PixelRegion region(GameTestHelper helper, int x, int y, int z) {
		return new PixelRegion(helper.absolutePos(FLOOR.above()), PixelGrid.index(x, y, z), 1);
	}

	private static void build(GameTestHelper helper, int x, int z, BlockState state) {
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		pixels.set(region(helper, x, 0, z).first(), Pixel.built(state));
		pixels.write();
	}

	private static BlockState there(GameTestHelper helper, int x, int z) {
		PixelGrid grid = Pixels.read(helper.getLevel(), helper.absolutePos(FLOOR.above()));
		return grid == null ? Blocks.AIR.defaultBlockState() : grid.get(x, 0, z);
	}

	/** Clicks the top of a pixel that lies on the floor. */
	private static void click(GameTestHelper helper, ServerPlayer player, int x, int z) {
		Testing.rightClick(player, Testing.hit(helper, FLOOR.above(), Direction.UP, x + 0.5, 1, z + 0.5));
	}

	private static int count(ServerPlayer player, ItemStack wanted) {
		return player.getInventory().getNonEquipmentItems().stream().filter(stack -> ItemStack.isSameItemSameComponents(stack, wanted)).mapToInt(ItemStack::getCount).sum();
	}

	private static StonecutterMenu stonecutter(GameTestHelper helper, ServerPlayer player) {
		build(helper, 4, 4, Blocks.STONECUTTER.defaultBlockState());
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		click(helper, player, 4, 4);
		helper.assertTrue(player.containerMenu instanceof StonecutterMenu, "the stonecutter opens");
		return (StonecutterMenu) player.containerMenu;
	}

	@GameTest(structure = EMPTY)
	public static void littleStonecutterCutsNormalThingsIntoTiny(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		StonecutterMenu menu = stonecutter(helper, player);

		// Shift clicked in, although a big stonecutter has no use for a blaze rod.
		player.getInventory().setItem(9, new ItemStack(Items.BLAZE_ROD, 2));
		menu.quickMoveStack(player, menu.slots.size() - 36);
		helper.assertValueEqual(menu.getSlot(0).getItem().getCount(), 2, "rods in the slot");
		menu.clickMenuButton(player, 0);
		helper.assertTrue(ItemStack.matches(menu.getSlot(1).getItem(), tiny(Items.BLAZE_ROD, 64)), "64 tiny rods, not " + menu.getSlot(1).getItem());
		menu.clicked(1, 0, ContainerInput.QUICK_MOVE, player);
		helper.assertValueEqual(count(player, tiny(Items.BLAZE_ROD, 1)), 128, "tiny rods from two");
		helper.assertTrue(menu.getSlot(0).getItem().isEmpty() && menu.getSlot(1).getItem().isEmpty(), "both used up");

		// Pearls stack to 16, so the rest goes into the pockets.
		player.getInventory().clearContent();
		menu.getSlot(0).set(new ItemStack(Items.ENDER_PEARL));
		menu.clickMenuButton(player, 0);
		menu.clicked(1, 0, ContainerInput.PICKUP, player);
		helper.assertValueEqual(menu.getCarried().getCount() + count(player, tiny(Items.ENDER_PEARL, 1)), 64, "tiny pearls");
		menu.setCarried(ItemStack.EMPTY);

		// What does not stack makes one, with its wear, also when swapped for another of the same.
		player.getInventory().clearContent();
		ItemStack worn = new ItemStack(Items.IRON_PICKAXE);
		worn.setDamageValue(10);
		menu.getSlot(0).set(worn);
		menu.clickMenuButton(player, 0);
		helper.assertTrue(menu.getSlot(1).getItem().getCount() == 1 && menu.getSlot(1).getItem().getDamageValue() == 10, "the worn one");
		menu.getSlot(0).set(new ItemStack(Items.IRON_PICKAXE));
		menu.clickMenuButton(player, 0);
		helper.assertValueEqual(menu.getSlot(1).getItem().getDamageValue(), 0, "wear of the new one");

		menu.getSlot(0).set(new ItemStack(GiantContent.SUN_ITEM.get()));
		helper.assertValueEqual(menu.getVisibleRecipes().size(), 0, "cuts of the sun");
		menu.getSlot(0).set(tiny(Items.BLAZE_ROD, 1));
		helper.assertValueEqual(menu.getVisibleRecipes().size(), 0, "a tiny rod is not cut again");
		menu.getSlot(0).set(ItemStack.EMPTY);
		player.closeContainer();
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aMixedGridMakesNothing(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		player.inventoryMenu.getSlot(1).set(tiny(Items.OAK_PLANKS, 1));
		player.inventoryMenu.getSlot(3).set(tiny(Items.OAK_PLANKS, 1));
		helper.assertTrue(TinyItem.isTiny(player.inventoryMenu.getSlot(0).getItem()), "tiny sticks");
		player.inventoryMenu.getSlot(3).set(new ItemStack(Items.OAK_PLANKS));
		helper.assertTrue(player.inventoryMenu.getSlot(0).getItem().isEmpty(), "nothing, not " + player.inventoryMenu.getSlot(0).getItem());
		player.inventoryMenu.getSlot(1).set(new ItemStack(Items.OAK_PLANKS));
		helper.assertTrue(player.inventoryMenu.getSlot(0).getItem().is(Items.STICK), "normal sticks");
		player.inventoryMenu.getSlot(1).set(ItemStack.EMPTY);
		player.inventoryMenu.getSlot(3).set(ItemStack.EMPTY);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aTinyMapZoomsOut(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		BlockPos at = player.blockPosition();
		ItemStack map = TinyItem.shrink(MapItem.create(helper.getLevel(), at.getX(), at.getZ(), (byte) 0, true, false));
		CraftingMenu menu = new CraftingMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), at));
		for (int i = 1; i <= 9; i++) {
			menu.getSlot(i).set(i == 5 ? map.copy() : tiny(Items.PAPER, 1));
		}
		menu.quickMoveStack(player, 0);
		ItemStack zoomed = player.getInventory().getNonEquipmentItems().stream().filter(stack -> stack.has(DataComponents.MAP_ID)).findFirst().orElse(ItemStack.EMPTY);
		helper.assertTrue(TinyItem.isTiny(zoomed), "a tiny map came out");
		helper.assertValueEqual((int) MapItem.getSavedData(zoomed, helper.getLevel()).scale, 1, "scale");
		helper.assertTrue(!zoomed.has(DataComponents.MAP_POST_PROCESSING), "nothing left to do to it");
		helper.succeed();
	}

	/** The experience in orbs near the floor, which are then taken away. */
	private static int takeExperience(GameTestHelper helper) {
		int sum = 0;
		for (ExperienceOrb orb : helper.getLevel().getEntitiesOfClass(ExperienceOrb.class, new AABB(helper.absolutePos(FLOOR.above())).inflate(1.5))) {
			CompoundTag saved = Testing.saved(orb);
			sum += orb.getValue() * Math.max(1, saved.getIntOr("Count", 1));
			orb.discard();
		}
		return sum;
	}

	@GameTest(structure = EMPTY)
	public static void tinySmeltingTeachesASixtyFourth(GameTestHelper helper) {
		onStone(helper);
		TinyFurnace furnace = new TinyFurnace(() -> {
		});
		CompoundTag used = new CompoundTag();
		// Gold is worth one for every normal piece.
		used.putInt("minecraft:gold_ingot_from_blasting_raw_gold", 192);
		CompoundTag saved = new CompoundTag();
		saved.put("used", used);
		takeExperience(helper);
		furnace.load(saved, helper.getLevel().registryAccess());
		furnace.spill(helper.getLevel(), region(helper, 4, 0, 4));
		helper.assertValueEqual(takeExperience(helper), 3, "experience for 192 tiny ingots");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void miningOreTeachesTiny(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		PixelRegion whole = new PixelRegion(helper.absolutePos(FLOOR.above()), 0, PixelGrid.SIZE);
		helper.setBlock(FLOOR.above(), Blocks.DIAMOND_ORE);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_PICKAXE));
		takeExperience(helper);
		PixelActions.remove(player, whole);
		int experience = takeExperience(helper);
		helper.assertTrue(experience >= 3 && experience <= 7, "as much as one diamond ore is worth: " + experience);

		helper.setBlock(FLOOR.above(), Blocks.DIAMOND_ORE);
		ItemStack silk = new ItemStack(Items.NETHERITE_PICKAXE);
		silk.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
		player.setItemInHand(InteractionHand.MAIN_HAND, silk);
		PixelActions.remove(player, whole);
		helper.assertValueEqual(takeExperience(helper), 0, "experience with silk touch");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aTinyCompassFindsLodestones(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		BlockPos big = FLOOR.above().east();
		helper.setBlock(big.below(), Blocks.STONE);
		helper.setBlock(big, Blocks.LODESTONE);
		Testing.move(helper, player, new Vec3(FLOOR.getX() + 0.9, FLOOR.getY() + 1, FLOOR.getZ() + 0.5));
		Testing.hold(player, Items.COMPASS, 2);
		Testing.rightClick(player, Testing.hit(helper, big, Direction.WEST, 0, 1, 8));
		helper.assertTrue(Testing.hasAdvancement(player, "adventure/use_lodestone"), "no advancement");
		ItemStack bound = player.getInventory().getNonEquipmentItems().stream().filter(stack -> stack.has(DataComponents.LODESTONE_TRACKER)).findFirst().orElse(ItemStack.EMPTY);
		helper.assertTrue(TinyItem.isTiny(bound) && TinyItem.grow(bound).is(Items.COMPASS), "a bound tiny compass, not " + bound);
		helper.assertValueEqual(count(player, tiny(Items.COMPASS, 1)), 1, "plain compasses left");
		bound.inventoryTick(helper.getLevel(), player, null);
		helper.assertTrue(pointsAt(bound, helper.absolutePos(big)), "points at the big one");
		// Somebody dug a little out of it.
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(big), PixelGrid.index(0, 1, 8), 1));
		helper.assertTrue(helper.getBlockState(big).getBlock() instanceof PixelBlock, "no hole");
		bound.inventoryTick(helper.getLevel(), player, null);
		helper.assertTrue(pointsAt(bound, helper.absolutePos(big)), "points at the one with a hole");
		Testing.hold(player, Items.COMPASS, 1);
		Testing.rightClick(player, Testing.hit(helper, big, Direction.WEST, 0, 5, 8));
		helper.assertTrue(pointsAt(player.getMainHandItem(), helper.absolutePos(big)), "a new tiny one links to it too");
		ServerPlayer friend = Testing.survivor(helper, new Vec3(FLOOR.getX() + 0.5, FLOOR.getY() + 1, FLOOR.getZ() + 0.5), Items.COMPASS);
		Testing.rightClick(friend, Testing.hit(helper, big, Direction.WEST, 0, 5, 8));
		helper.assertTrue(Testing.hasAdvancement(friend, "adventure/use_lodestone"), "no advancement for a dug one");
		helper.assertTrue(friend.getMainHandItem().is(Items.COMPASS) && pointsAt(friend.getMainHandItem(), helper.absolutePos(big)), "and one of normal size");
		// The same with nobody standing up straight.
		for (ServerPlayer crouching : new ServerPlayer[] {player, friend}) {
			ItemStack compass = new ItemStack(Items.COMPASS);
			crouching.setItemInHand(InteractionHand.MAIN_HAND, crouching == player ? TinyItem.shrink(compass) : compass);
			crouching.setShiftKeyDown(true);
			Testing.rightClick(crouching, Testing.hit(helper, big, Direction.WEST, 0, 5, 8));
			crouching.setShiftKeyDown(false);
			helper.assertTrue(pointsAt(crouching.getMainHandItem(), helper.absolutePos(big)), "does not link for " + (crouching == player ? "the tiny one" : "a friend") + " who crouches");
		}
		helper.setBlock(big, Blocks.AIR);
		bound.inventoryTick(helper.getLevel(), player, null);
		helper.assertTrue(bound.get(DataComponents.LODESTONE_TRACKER).target().isEmpty(), "forgets a broken one");

		Testing.move(helper, player, Vec3.atBottomCenterOf(FLOOR.above()));
		player.getInventory().clearContent();
		build(helper, 4, 4, Blocks.LODESTONE.defaultBlockState());
		Testing.hold(player, Items.COMPASS, 1);
		click(helper, player, 4, 4);
		ItemStack little = player.getMainHandItem();
		little.inventoryTick(helper.getLevel(), player, EquipmentSlot.MAINHAND);
		helper.assertTrue(TinyItem.isTiny(little) && pointsAt(little, helper.absolutePos(FLOOR.above())), "points at the little one");
		ServerPlayer other = Testing.tiny(helper, Vec3.atBottomCenterOf(FLOOR.above()), Items.COMPASS);
		helper.assertFalse(Testing.hasAdvancement(other, "adventure/use_lodestone"), "has the advancement for nothing");
		Testing.hold(other, Items.COMPASS, 1);
		click(helper, other, 4, 4);
		helper.assertTrue(Testing.hasAdvancement(other, "adventure/use_lodestone"), "no advancement for a little one");
		build(helper, 4, 4, Blocks.AIR.defaultBlockState());
		little.inventoryTick(helper.getLevel(), player, EquipmentSlot.MAINHAND);
		helper.assertTrue(little.get(DataComponents.LODESTONE_TRACKER).target().isEmpty(), "forgets a little one that is gone");
		helper.succeed();
	}

	private static boolean pointsAt(ItemStack compass, BlockPos pos) {
		LodestoneTracker tracker = compass.get(DataComponents.LODESTONE_TRACKER);
		return tracker != null && tracker.target().map(target -> target.pos().equals(pos)).orElse(false);
	}

	/** A tiny map with this spot in its middle. The game puts its maps on a grid, and tests can fall on an edge. */
	private static ItemStack mapAround(GameTestHelper helper, BlockPos middle) {
		CompoundTag saved = new CompoundTag();
		saved.putString("dimension", helper.getLevel().dimension().identifier().toString());
		saved.putInt("xCenter", middle.getX());
		saved.putInt("zCenter", middle.getZ());
		saved.putByteArray("colors", new byte[128 * 128]);
		MapId id = helper.getLevel().getFreeMapId();
		helper.getLevel().setMapData(id, MapItemSavedData.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow());
		ItemStack map = new ItemStack(Items.FILLED_MAP);
		map.set(DataComponents.MAP_ID, id);
		return TinyItem.shrink(map);
	}

	@GameTest(structure = EMPTY)
	public static void aTinyMapMarksBanners(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		BlockPos big = FLOOR.above().east();
		helper.setBlock(big.below(), Blocks.STONE);
		helper.setBlock(big, Blocks.BANNER.pick(DyeColor.RED));
		Testing.move(helper, player, new Vec3(FLOOR.getX() + 0.9, FLOOR.getY() + 1, FLOOR.getZ() + 0.5));
		ItemStack map = mapAround(helper, helper.absolutePos(big));
		MapItemSavedData data = MapItem.getSavedData(map, helper.getLevel());
		player.setItemInHand(InteractionHand.MAIN_HAND, map);
		Testing.rightClick(player, Testing.hit(helper, big, Direction.WEST, 7, 8, 8));
		helper.assertValueEqual(data.getBanners().size(), 1, "marks for a big banner");
		Testing.rightClick(player, Testing.hit(helper, big, Direction.WEST, 7, 8, 8));
		helper.assertValueEqual(data.getBanners().size(), 0, "marks after clicking again");
		helper.setBlock(big, Blocks.AIR);

		Testing.move(helper, player, Vec3.atBottomCenterOf(FLOOR.above()));
		build(helper, 4, 4, Blocks.BANNER.pick(DyeColor.BLUE).defaultBlockState());
		click(helper, player, 4, 4);
		helper.assertValueEqual(data.getBanners().size(), 1, "marks for a little banner");
		helper.assertValueEqual(data.getBanners().iterator().next().color(), DyeColor.BLUE, "color");
		BlockPos banner = helper.absolutePos(FLOOR.above());
		data.checkBanners(helper.getLevel(), banner.getX(), banner.getZ());
		helper.assertValueEqual(data.getBanners().size(), 1, "the mark stays while the banner does");
		build(helper, 4, 4, Blocks.AIR.defaultBlockState());
		data.checkBanners(helper.getLevel(), banner.getX(), banner.getZ());
		helper.assertValueEqual(data.getBanners().size(), 0, "and goes with it");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aTinyBottleCatchesDragonsBreath(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		EnderDragon dragon = EntityTypes.ENDER_DRAGON.create(helper.getLevel(), EntitySpawnReason.COMMAND);
		Vec3 at = player.position();
		AreaEffectCloud cloud = new AreaEffectCloud(helper.getLevel(), at.x, at.y, at.z);
		cloud.setOwner(dragon);
		cloud.setRadius(3.0F);
		helper.getLevel().addFreshEntity(cloud);
		Testing.hold(player, Items.GLASS_BOTTLE, 1);
		player.gameMode.useItem(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
		helper.assertTrue(ItemStack.matches(player.getMainHandItem(), tiny(Items.DRAGON_BREATH, 1)), "tiny breath, not " + player.getMainHandItem());
		helper.assertValueEqual(cloud.getRadius(), 2.5F, "the cloud");
		cloud.discard();
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aLittleCauldronWashesBannersAndBoxes(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		build(helper, 4, 4, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
		ItemStack banners = new ItemStack(Items.BANNER.pick(DyeColor.WHITE), 2);
		var patterns = helper.getLevel().registryAccess().lookupOrThrow(Registries.BANNER_PATTERN);
		banners.set(DataComponents.BANNER_PATTERNS, new BannerPatternLayers(List.of(
			new BannerPatternLayers.Layer(patterns.getOrThrow(BannerPatterns.CROSS), DyeColor.RED),
			new BannerPatternLayers.Layer(patterns.getOrThrow(BannerPatterns.BORDER), DyeColor.BLUE)
		)));
		player.setItemInHand(InteractionHand.MAIN_HAND, TinyItem.shrink(banners));
		click(helper, player, 4, 4);
		ItemStack washed = player.getInventory().getNonEquipmentItems().stream()
			.filter(stack -> stack.getOrDefault(DataComponents.BANNER_PATTERNS, BannerPatternLayers.EMPTY).layers().size() == 1)
			.findFirst().orElse(ItemStack.EMPTY);
		helper.assertTrue(TinyItem.isTiny(washed), "one banner lost its top pattern");
		helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "banners still in the hand");
		helper.assertValueEqual(there(helper, 4, 4).getValue(LayeredCauldronBlock.LEVEL), 2, "water");

		player.getInventory().clearContent();
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.DYED_SHULKER_BOX.pick(DyeColor.RED), 1));
		click(helper, player, 4, 4);
		helper.assertTrue(ItemStack.isSameItem(TinyItem.grow(player.getMainHandItem()), new ItemStack(Items.SHULKER_BOX)), "plain again, not " + player.getMainHandItem());
		helper.assertValueEqual(there(helper, 4, 4).getValue(LayeredCauldronBlock.LEVEL), 1, "water");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void tinyBucketsAndBottlesOnLittleGround(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		build(helper, 4, 4, Blocks.POWDER_SNOW.defaultBlockState());
		Testing.hold(player, Items.BUCKET, 1);
		click(helper, player, 4, 4);
		helper.assertTrue(ItemStack.matches(player.getMainHandItem(), tiny(Items.POWDER_SNOW_BUCKET, 1)), "tiny powder snow, not " + player.getMainHandItem());
		helper.assertTrue(there(helper, 4, 4).isAir(), "the snow is gone");

		build(helper, 4, 4, Blocks.DIRT.defaultBlockState());
		player.setItemInHand(InteractionHand.MAIN_HAND, TinyItem.shrink(PotionContents.createItemStack(Items.POTION, Potions.WATER)));
		click(helper, player, 4, 4);
		helper.assertTrue(there(helper, 4, 4).is(Blocks.MUD), "mud, not " + there(helper, 4, 4));
		helper.assertTrue(ItemStack.matches(player.getMainHandItem(), tiny(Items.GLASS_BOTTLE, 1)), "an empty bottle, not " + player.getMainHandItem());
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void tinyShearsOnMooshroomsAndSnowGolems(GameTestHelper helper) {
		ServerPlayer player = onStone(helper);
		MushroomCow cow = helper.spawnWithNoFreeWill(EntityTypes.MOOSHROOM, FLOOR.above());
		Testing.hold(player, Items.SHEARS, 1);
		for (int i = 0; i < 63; i++) {
			player.interactOn(cow, InteractionHand.MAIN_HAND, Vec3.ZERO);
		}
		helper.assertTrue(cow.isAlive(), "still a mooshroom");
		player.interactOn(cow, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(!cow.isAlive(), "nothing left on it");
		List<Cow> cows = helper.getLevel().getEntitiesOfClass(Cow.class, new AABB(helper.absolutePos(FLOOR.above())).inflate(1.0));
		helper.assertTrue(cows.stream().anyMatch(found -> found.getType() == EntityTypes.COW), "a cow now");
		helper.assertValueEqual(Testing.tinyCount(player, Items.RED_MUSHROOM), 5 * 64, "tiny mushrooms");
		cows.forEach(Cow::discard);

		SnowGolem golem = helper.spawnWithNoFreeWill(EntityTypes.SNOW_GOLEM, FLOOR.above());
		for (int i = 0; i < 64; i++) {
			player.interactOn(golem, InteractionHand.MAIN_HAND, Vec3.ZERO);
		}
		helper.assertTrue(!golem.hasPumpkin(), "the pumpkin is off");
		helper.assertValueEqual(Testing.tinyCount(player, Items.CARVED_PUMPKIN), 64, "tiny pumpkins");
		golem.discard();
		helper.succeed();
	}
}
