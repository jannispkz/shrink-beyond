package shrinkbeyond.dev;

import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.DyeColor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.recipebook.ServerPlaceRecipe;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.ShulkerBoxSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestNamespace;
import net.minecraftforge.items.IItemHandler;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.car.ToyCar;
import shrinkbeyond.car.ToyCars;
import shrinkbeyond.interact.Hideouts;
import shrinkbeyond.interact.InnerLadder;
import shrinkbeyond.little.LittleArrow;
import shrinkbeyond.little.Littles;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.DugBlock;
import shrinkbeyond.play.LittleContainer;
import shrinkbeyond.play.LittleMachines;
import shrinkbeyond.play.LittleSigns;
import shrinkbeyond.play.LittleStonecutter;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinySize;

/** Small things that should work as they do at normal size. Not part of the finished mod. */
@GameTestNamespace(ShrinkBeyond.ID)
public class SmallThingsTests {
	private static final String EMPTY = "shrinkbeyond:empty";
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static void build(GameTestHelper helper, int x, int y, int z, BlockState state) {
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		BlockPos origin = helper.absolutePos(BLOCK);
		pixels.set(new BlockPos(origin.getX() * 16 + x, origin.getY() * 16 + y, origin.getZ() * 16 + z), Pixel.built(state));
		pixels.updateNeighbours();
		helper.assertTrue(pixels.write(), "could not build");
	}

	private static BlockState at(GameTestHelper helper, int x, int y, int z) {
		return Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).get(x, y, z);
	}

	private static PixelBlockEntity pixels(GameTestHelper helper) {
		return (PixelBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(BLOCK));
	}

	private static LittleContainer inside(GameTestHelper helper, int x, int y, int z) {
		return pixels(helper).container(PixelGrid.index(x, y, z));
	}

	private static ItemStack tiny(Item item, int count) {
		return TinyItem.shrink(new ItemStack(item, count));
	}

	private static ServerPlayer player(GameTestHelper helper, double x, double z) {
		return Testing.tiny(helper, Testing.pixel(BLOCK, x, 0, z), Items.AIR);
	}

	private static void onFloor(GameTestHelper helper, ServerPlayer player, ItemStack held, double x, double z) {
		player.setItemInHand(InteractionHand.MAIN_HAND, held);
		Testing.rightClick(player, Testing.hit(helper, BLOCK.below(), Direction.UP, x, 16, z));
	}

	private static List<ItemEntity> lying(GameTestHelper helper, Item item) {
		return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(2.0), there -> TinyItem.grow(there.getItem()).is(item));
	}

	// Items

	@GameTest(structure = EMPTY)
	public static void aTinyNothingIsHarmless(GameTestHelper helper) {
		ItemStack nothing = new ItemStack(tiny(Items.STONE, 1).getItem());
		helper.assertFalse(TinyItem.isTiny(nothing), "should be nothing in particular");
		nothing.getHoverName().getString();
		nothing.getUseAnimation();
		ServerPlayer player = player(helper, 8.5, 8.5);
		player.setItemInHand(InteractionHand.MAIN_HAND, nothing);
		player.doTick();
		player.gameMode.useItem(player, helper.getLevel(), nothing, InteractionHand.MAIN_HAND);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aBurntTinyBoxSpillsWhatWasInIt(GameTestHelper helper) {
		ItemStack box = new ItemStack(Items.SHULKER_BOX);
		box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(tiny(Items.DIAMOND, 5))));
		Vec3 at = helper.absoluteVec(Vec3.atCenterOf(BLOCK));
		ItemEntity dropped = new ItemEntity(helper.getLevel(), at.x, at.y, at.z, TinyItem.shrink(box));
		helper.getLevel().addFreshEntity(dropped);
		dropped.hurt(helper.getLevel().damageSources().cactus(), 100.0F);
		helper.assertTrue(dropped.isRemoved(), "the box is still there");
		helper.assertValueEqual(lying(helper, Items.DIAMOND).stream().mapToInt(item -> item.getItem().getCount()).sum(), 5, "diamonds out of the box");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void nothingThatHoldsSomethingIsCut(GameTestHelper helper) {
		ItemStack loaded = new ItemStack(Items.CROSSBOW);
		helper.assertTrue(LittleStonecutter.canCut(loaded), "an empty crossbow");
		loaded.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(new ItemStackTemplate(Items.FIREWORK_ROCKET)));
		helper.assertFalse(LittleStonecutter.canCut(loaded), "a loaded crossbow");
		helper.assertFalse(LittleStonecutter.canCut(new ItemStack(Items.AXOLOTL_BUCKET)), "an axolotl");
		helper.assertTrue(LittleStonecutter.canCut(new ItemStack(Items.WATER_BUCKET)), "only water");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void theRecipeBookDropsNothing(GameTestHelper helper) {
		ServerPlayer player = player(helper, 8.5, 8.5);
		// Full but for one slot, and two kinds of tiny things to put away.
		for (int slot = 1; slot < 36; slot++) {
			player.getInventory().setItem(slot, new ItemStack(Items.IRON_SWORD));
		}
		player.getInventory().setItem(0, ItemStack.EMPTY);
		InventoryMenu menu = player.inventoryMenu;
		menu.getSlot(1).set(tiny(Items.OAK_PLANKS, 2));
		menu.getSlot(2).set(tiny(Items.COBBLESTONE, 2));
		RecipeHolder<?> sticks = helper.getLevel().recipeAccess().byKey(Testing.recipe("stick")).orElseThrow();
		player.getRecipeBook().add(sticks.id());
		menu.handlePlacement(false, false, sticks, helper.getLevel(), player.getInventory());
		helper.assertTrue(lying(helper, Items.OAK_PLANKS).isEmpty() && lying(helper, Items.COBBLESTONE).isEmpty(), "dropped on the floor");
		helper.assertTrue(TinyItem.grow(menu.getSlot(2).getItem()).is(Items.COBBLESTONE), "should have been left in the grid");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aTippedArrowInTheGroundStaysTiny(GameTestHelper helper) throws ReflectiveOperationException {
		ItemStack tipped = PotionContents.createItemStack(Items.TIPPED_ARROW, Potions.POISON);
		Vec3 at = helper.absoluteVec(Testing.pixel(BLOCK, 8, 4, 8));
		LittleArrow.shoot(helper.getLevel(), at, Direction.DOWN, TinyItem.shrink(tipped), false);
		LittleArrow arrow = helper.getLevel().getEntitiesOfClass(LittleArrow.class, new AABB(helper.absolutePos(BLOCK)).inflate(1.0)).getFirst();
		helper.assertTrue(arrow.getColor() != -1, "should look like it is tipped");
		Method ground = AbstractArrow.class.getDeclaredMethod("setInGround", boolean.class);
		Field time = AbstractArrow.class.getDeclaredField("inGroundTime");
		ground.setAccessible(true);
		time.setAccessible(true);
		ground.invoke(arrow, true);
		time.setInt(arrow, 700);
		floor(helper);
		arrow.setPos(helper.absoluteVec(Testing.pixel(BLOCK, 8, -0.2, 8)));
		arrow.tick();
		ItemStack left = arrow.getPickupItemStackOrigin();
		arrow.discard();
		helper.assertTrue(TinyItem.isTiny(left), "became a normal " + left);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aFriendsThingsAreNotUsedToUndo(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.DIRT);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8.5, 16, 8.5), Items.IRON_SHOVEL);
		ServerPlayer friend = Testing.tiny(helper, Testing.pixel(BLOCK, 10.5, 16, 8.5), Items.AIR);
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(8, 15, 8), 1));
		Testing.pickUp(player);
		helper.assertValueEqual(Testing.tinyCount(player, Items.DIRT), 1, "dug");
		Vec3 at = friend.position();
		ItemEntity thrown = new ItemEntity(helper.getLevel(), at.x, at.y, at.z, tiny(Items.DIRT, 1));
		thrown.setThrower(friend);
		helper.getLevel().addFreshEntity(thrown);
		PixelActions.undo(player);
		helper.assertBlockPresent(Blocks.DIRT, BLOCK);
		helper.assertTrue(thrown.isAlive() && thrown.getItem().getCount() == 1, "took what a friend threw");
		helper.assertValueEqual(player.getInventory().countItem(tiny(Items.DIRT, 1).getItem()), 0, "paid with");
		helper.succeed();
	}

	/** With the size of a big one, a car would catch every click of whoever carries it. A player's game makes its own, so right from the start. */
	@GameTest(structure = EMPTY)
	public static void aCarIsAsBigAsItLooks(GameTestHelper helper) {
		ToyCar car = ToyCars.TYPE.get().create(helper.getLevel(), EntitySpawnReason.COMMAND);
		helper.assertTrue(car.getBbWidth() < 0.25F && car.getBoundingBox().getXsize() < 0.25, "a car as wide as " + car.getBoundingBox().getXsize());
		helper.succeed();
	}

	/** Also one from before it was saved where everything lies, which starts over from the first place. */
	@GameTest(structure = EMPTY)
	public static void aCarKeepsEverythingInItsPlace(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = Testing.tiny(helper, new Vec3(2.5, 2.0, 2.4), Items.AIR);
		player.setShiftKeyDown(true);
		ToyCar car = ToyCars.TYPE.get().create(helper.getLevel(), EntitySpawnReason.COMMAND);
		car.setPos(helper.absoluteVec(new Vec3(2.5, 2.0, 2.5)));
		helper.getLevel().addFreshEntity(car);
		car.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
		player.containerMenu.getSlot(3).set(new ItemStack(Items.DIAMOND, 2));
		player.containerMenu.getSlot(8).set(new ItemStack(Items.DIAMOND, 3));
		player.closeContainer();
		CompoundTag saved = Testing.saved(car);
		for (boolean old : new boolean[] {false, true}) {
			if (old) {
				saved.getListOrEmpty("GloveCompartment").forEach(inside -> ((CompoundTag) inside).remove("Slot"));
			}
			car.load(Testing.read(helper, saved));
			car.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
			helper.assertValueEqual(player.containerMenu.getSlot(0).getItem().getCount(), old ? 5 : 0, "in the first place, old: " + old);
			helper.assertValueEqual(player.containerMenu.getSlot(3).getItem().getCount(), old ? 0 : 2, "in the fourth place, old: " + old);
			helper.assertValueEqual(player.containerMenu.getSlot(8).getItem().getCount(), old ? 0 : 3, "in the last place, old: " + old);
			player.closeContainer();
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void tinyThingsSayAsMuchAsNormalOnes(GameTestHelper helper) {
		ServerPlayer player = Testing.tiny(helper, new Vec3(2.5, 2.0, 2.4), Items.AIR);
		ItemStack box = new ItemStack(Items.SHULKER_BOX);
		box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND, 3))));
		ItemStack bundle = new ItemStack(Items.BUNDLE);
		bundle.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(new ItemStackTemplate(Items.DIAMOND, 3))));
		for (ItemStack normal : new ItemStack[] {PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS), box}) {
			List<Component> lines = normal.getTooltipLines(Item.TooltipContext.of(helper.getLevel()), player, TooltipFlag.NORMAL);
			List<Component> tiny = TinyItem.shrink(normal).getTooltipLines(Item.TooltipContext.of(helper.getLevel()), player, TooltipFlag.NORMAL);
			helper.assertTrue(lines.size() > 1, "nothing to say about " + normal);
			// Only the name is another one.
			helper.assertValueEqual(tiny.subList(1, tiny.size()), lines.subList(1, lines.size()), "what it says about tiny " + normal);
		}
		helper.assertTrue(TinyItem.shrink(bundle).getTooltipImage().isPresent(), "no picture of what is in a bundle");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void nothingHoldsItself(GameTestHelper helper) {
		floor(helper);
		ToyCar car = ToyCars.TYPE.get().create(helper.getLevel(), EntitySpawnReason.COMMAND);
		car.setPos(helper.absoluteVec(new Vec3(2.5, 2.0, 2.5)));
		helper.getLevel().addFreshEntity(car);
		ServerPlayer driver = Testing.tiny(helper, new Vec3(2.5, 2.0, 2.4), Items.AIR);
		driver.setShiftKeyDown(true);
		car.interact(driver, InteractionHand.MAIN_HAND, Vec3.ZERO);
		Slot compartment = driver.containerMenu.getSlot(0);
		ItemStack[] holders = {
			new ItemStack(ToyCars.ITEM.get()), tiny(ToyCars.ITEM.get(), 1), new ItemStack(Items.SHULKER_BOX), tiny(Items.SHULKER_BOX, 1)
		};
		for (ItemStack holder : holders) {
			String name = holder.getHoverName().getString();
			helper.assertFalse(compartment.mayPlace(holder), name + " in a car");
			helper.assertFalse(new ShulkerBoxSlot(new SimpleContainer(1), 0, 0, 0).mayPlace(holder), name + " in a box");
			helper.assertValueEqual(BundleContents.EMPTY.asMutable().tryInsert(holder.copy()), 0, name + " in a bundle");
		}
		helper.assertTrue(compartment.mayPlace(new ItemStack(Items.STONE)) && compartment.mayPlace(tiny(Items.STONE, 1)), "anything else fits");
		// What was already in there from before can still be taken out.
		compartment.set(holders[0]);
		helper.assertTrue(compartment.mayPickup(driver), "stuck in there");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aHitCarKeepsWhatIsInIt(GameTestHelper helper) {
		floor(helper);
		ServerPlayer builder = Testing.survivor(helper, new Vec3(2.5, 2.0, 1.5), Items.AIR);
		builder.setGameMode(GameType.CREATIVE);
		for (boolean full : new boolean[] {true, false}) {
			ItemStack stack = new ItemStack(ToyCars.ITEM.get());
			if (full) {
				stack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND, 3))));
			}
			builder.setItemInHand(InteractionHand.MAIN_HAND, stack);
			Testing.rightClick(builder, Testing.hit(helper, BLOCK.below(), Direction.UP, 8, 16, 8));
			ToyCar car = helper.getLevel().getEntitiesOfClass(ToyCar.class, new AABB(helper.absolutePos(BLOCK)).inflate(1.0)).getFirst();
			car.hurt(helper.getLevel().damageSources().playerAttack(builder), 1.0F);
			helper.assertTrue(car.isRemoved(), "still there");
			List<ItemEntity> left = lying(helper, ToyCars.ITEM.get());
			helper.assertValueEqual(left.size(), full ? 1 : 0, "cars on the floor, full: " + full);
			if (full) {
				helper.assertValueEqual(left.getFirst().getItem().get(DataComponents.CONTAINER).copyOne().getCount(), 3, "diamonds in it");
				left.getFirst().discard();
			}
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void mendingMakesNothingOutOfNothing(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.OAK_SLAB);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8.5, 8, 8.5), Items.AIR);
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(4, 7, 4), 1));
		Testing.pickUp(player);
		helper.assertValueEqual(Testing.tinyCount(player, Items.OAK_PLANKS), 1, "planks, worth two slabs");
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.OAK_SLAB, 3));
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 4.5, 7, 4.5));
		helper.assertTrue(Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).untouched(helper.absolutePos(BLOCK)).is(Blocks.OAK_SLAB), "not mended");
		helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "slabs left");
		PixelActions.undo(player);
		helper.assertValueEqual(player.getMainHandItem().getCount(), 3, "slabs after undoing");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aHoleIsMendedInAnyOrder(GameTestHelper helper) {
		BlockPos pos = helper.absolutePos(BLOCK);
		for (boolean bottomFirst : new boolean[] {true, false}) {
			helper.setBlock(BLOCK, Blocks.DIRT);
			// Two wide, high and deep, so the first piece put back touches little of what is left.
			List<BlockPos> hole = null;
			for (int y = 2; hole == null; y++) {
				List<BlockPos> spots = BlockPos.betweenClosedStream(8, y, 0, 9, y + 1, 1).map(BlockPos::immutable).toList();
				PixelGrid dirt = Pixels.read(helper.getLevel(), pos);
				hole = spots.stream().allMatch(at -> dirt.get(at.getX(), at.getY(), at.getZ()).is(Blocks.DIRT)) ? spots : null;
			}
			ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 9, hole.getFirst().getY(), -1.5), Items.AIR);
			for (BlockPos at : hole) {
				PixelActions.remove(player, new PixelRegion(pos, PixelGrid.index(at.getX(), at.getY(), at.getZ()), 1));
			}
			helper.assertValueEqual(Testing.tinyCount(player, Items.DIRT), 8, "dirt dug");
			Testing.hold(player, Items.DIRT, 8);
			for (BlockPos at : bottomFirst ? hole : hole.reversed()) {
				Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 1));
			}
			helper.assertBlockPresent(Blocks.DIRT, BLOCK);
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void sandIsMendedFromTheBottom(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.SAND);
		BlockPos pos = helper.absolutePos(BLOCK);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8.5, 16, 8.5), Items.AIR);
		PixelActions.remove(player, new PixelRegion(pos, PixelGrid.index(4, 14, 4), 1));
		PixelActions.remove(player, new PixelRegion(pos, PixelGrid.index(4, 15, 4), 1));
		Testing.hold(player, Items.SAND, 2);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 4.5, 14, 4.5));
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 4.5, 15, 4.5));
		helper.assertBlockPresent(Blocks.SAND, BLOCK);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void littleGrassNeedsSilkTouch(GameTestHelper helper) {
		floor(helper);
		BlockPos above = helper.absolutePos(BLOCK.above());
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK.above(), 8.5, 0, 8.5), Items.AIR);
		Testing.hold(player, Items.GRASS_BLOCK, 2);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 4.5, 16, 4.5));
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 10.5, 16, 10.5));
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		PixelActions.dig(player, new PixelRegion(above, PixelGrid.index(4, 0, 4), 1));
		helper.assertValueEqual(Testing.tinyCount(player, Items.DIRT), 1, "dirt from little grass");
		helper.assertValueEqual(Testing.tinyCount(player, Items.GRASS_BLOCK), 0, "grass without silk touch");
		ItemStack shovel = new ItemStack(Items.DIAMOND_SHOVEL);
		shovel.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
		player.setItemInHand(InteractionHand.MAIN_HAND, shovel);
		PixelActions.dig(player, new PixelRegion(above, PixelGrid.index(10, 0, 10), 1));
		helper.assertValueEqual(Testing.tinyCount(player, Items.GRASS_BLOCK), 1, "grass with silk touch");
		helper.succeed();
	}

	// Other people's land

	private static void knock(GameTestHelper helper, ServerPlayer player, BlockPos block) {
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		player.setShiftKeyDown(true);
		Testing.rightClick(player, Testing.hit(helper, block, Direction.UP, 8, 16, 8));
		player.setShiftKeyDown(false);
	}

	@GameTest(structure = EMPTY)
	public static void nobodyGetsInWhereTheyCannotGetOut(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.BARREL);
		helper.setBlock(BLOCK.east(2), Blocks.BARREL);
		GiantDigTests.claim(helper, BLOCK.east(2), BLOCK.east(2));
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK.east(2), 8, 16, 8), Items.AIR);
		knock(helper, player, BLOCK.east(2));
		helper.assertFalse(Hideouts.isHidden(player), "got into a barrel they may not dig out of");
		Testing.move(helper, player, Testing.pixel(BLOCK, 8, 16, 8));
		player.setGameMode(GameType.ADVENTURE);
		knock(helper, player, BLOCK);
		helper.assertFalse(Hideouts.isHidden(player), "got in as someone who cannot dig");
		player.setGameMode(GameType.SURVIVAL);
		knock(helper, player, BLOCK);
		helper.assertTrue(Hideouts.isHidden(player), "should get into their own");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aBedDoesNotReachOntoClaimedLand(GameTestHelper helper) {
		floor(helper);
		GiantDigTests.claim(helper, BLOCK.south(), BLOCK.south());
		// Looking south, so the head would be in the next block.
		ServerPlayer player = player(helper, 8.5, 12.5);
		onFloor(helper, player, tiny(Items.BED.pick(DyeColor.RED), 1), 8.5, 15.5);
		helper.assertBlockPresent(Blocks.AIR, BLOCK);
		helper.assertBlockPresent(Blocks.AIR, BLOCK.south());
		helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "beds left");
		onFloor(helper, player, tiny(Items.BED.pick(DyeColor.RED), 1), 8.5, 14.5);
		helper.assertTrue(at(helper, 8, 0, 15).is(Blocks.BED.pick(DyeColor.RED)), "should fit right up to it");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void laddersAndStandsAreBuilding(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.CAULDRON);
		BlockPos origin = helper.absolutePos(BLOCK);
		InnerLadder.hang(helper.getLevel(), new InnerLadder.Spot(
			new BlockPos(origin.getX() * 16 + 2, origin.getY() * 16 + 5, origin.getZ() * 16 + 8), Direction.EAST
		));
		InnerLadder ladder = helper.getLevel().getEntitiesOfClass(InnerLadder.class, new AABB(origin)).getFirst();
		GiantDigTests.claim(helper, BLOCK, BLOCK);
		ServerPlayer player = player(helper, 8.5, 8.5);
		ladder.hurt(helper.getLevel().damageSources().playerAttack(player), 1.0F);
		helper.assertTrue(ladder.isAlive(), "took a ladder from claimed land");

		player.setGameMode(GameType.ADVENTURE);
		Testing.move(helper, player, Testing.pixel(BLOCK.east(), 8.5, 0, 8.5));
		Testing.hold(player, Items.ARMOR_STAND, 1);
		Testing.rightClick(player, Testing.hit(helper, BLOCK.east().below(), Direction.UP, 10.5, 16, 8.5));
		helper.assertTrue(helper.getLevel().getEntitiesOfClass(ArmorStand.class, new AABB(helper.absolutePos(BLOCK.east()))).isEmpty(), "set up in adventure mode");
		player.setGameMode(GameType.SURVIVAL);
		Testing.rightClick(player, Testing.hit(helper, BLOCK.east().below(), Direction.UP, 10.5, 16, 8.5));
		helper.assertValueEqual(helper.getLevel().getEntitiesOfClass(ArmorStand.class, new AABB(helper.absolutePos(BLOCK.east()))).size(), 1, "stands");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aMushroomWithoutRoomIsNoMeal(GameTestHelper helper) {
		for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(4, 4, 4))) {
			helper.setBlock(pos, Blocks.BEDROCK);
		}
		helper.setBlock(BLOCK, Blocks.AIR);
		ServerPlayer player = player(helper, 8.5, 8.5);
		player.getFoodData().setFoodLevel(10);
		for (ItemStack mushroom : new ItemStack[] {tiny(Items.BROWN_MUSHROOM, 1), new ItemStack(Items.BROWN_MUSHROOM)}) {
			player.setItemInHand(InteractionHand.MAIN_HAND, mushroom);
			player.startUsingItem(InteractionHand.MAIN_HAND);
			helper.assertFalse(player.isUsingItem(), "eats it with nowhere to grow");
		}
		for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(1, 2, 1), new BlockPos(3, 4, 3))) {
			helper.setBlock(pos, Blocks.AIR);
		}
		player.startUsingItem(InteractionHand.MAIN_HAND);
		helper.assertTrue(player.isUsingItem(), "should eat it where there is room");
		player.stopUsingItem();
		helper.succeed();
	}

	/** The key for getting smaller works while chewing too, and then the mushroom would do nothing. */
	@GameTest(structure = EMPTY)
	public static void aMushroomIsNoMealWhileGettingSmaller(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 8.5, 8.5);
		player.getFoodData().setFoodLevel(10);
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.BROWN_MUSHROOM, 1));
		player.startUsingItem(InteractionHand.MAIN_HAND);
		while (player.isUsingItem() && player.getUseItemRemainingTicks() > 2) {
			player.doTick();
		}
		helper.assertTrue(player.isUsingItem(), "should be chewing");
		TinySize.shrink(player);
		for (int i = 0; i < 4; i++) {
			player.doTick();
		}
		helper.assertFalse(player.isUsingItem(), "still chewing");
		helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "mushrooms");
		helper.assertValueEqual(player.getFoodData().getFoodLevel(), 10, "food");
		helper.succeed();
	}

	// Machines

	@GameTest(structure = EMPTY)
	public static void aLittleDropperThrows(GameTestHelper helper) {
		floor(helper);
		BlockState dropper = Blocks.DROPPER.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST);
		build(helper, 3, 4, 8, dropper);
		inside(helper, 3, 4, 8).setItem(0, tiny(Items.DIAMOND, 1));
		PixelRegion region = new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(3, 4, 8), 1);
		LittleMachines.fire(helper.getLevel(), region, dropper, inside(helper, 3, 4, 8));
		List<ItemEntity> out = lying(helper, Items.DIAMOND);
		helper.assertValueEqual(out.size(), 1, "thrown");
		// A big one throws at 0.2 to 0.3 blocks a tick, give or take 0.1.
		double speed = out.getFirst().getDeltaMovement().x * 16.0;
		helper.assertTrue(speed > 0.09 && speed < 0.41, "thrown at " + speed);
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = 200)
	public static void littleHoppersTakeEightTicks(GameTestHelper helper) {
		floor(helper);
		build(helper, 8, 0, 8, Blocks.CHEST.defaultBlockState());
		build(helper, 8, 1, 8, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
		inside(helper, 8, 1, 8).setItem(0, tiny(Items.DIAMOND, 11));
		long[] times = new long[2];
		helper.onEachTick(() -> {
			int there = inside(helper, 8, 0, 8).getItem(0).getCount();
			times[0] = there == 1 && times[0] == 0 ? helper.getTick() : times[0];
			times[1] = there == 11 && times[1] == 0 ? helper.getTick() : times[1];
		});
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(times[1] != 0, "not all through yet"))
			.thenExecute(() -> helper.assertValueEqual(times[1] - times[0], 80L, "ticks for ten things"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = 200)
	public static void aRowOfLittleHoppersTakesItsTime(GameTestHelper helper) {
		floor(helper);
		build(helper, 12, 0, 8, Blocks.CHEST.defaultBlockState());
		// Side by side, as each also takes from the one above it.
		for (int x = 11; x >= 8; x--) {
			build(helper, x, 0, 8, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.EAST));
		}
		inside(helper, 8, 0, 8).setItem(0, tiny(Items.DIAMOND, 1));
		long start = helper.getTick();
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertFalse(inside(helper, 12, 0, 8).isEmpty(), "not there yet"))
			.thenExecute(() -> helper.assertTrue(helper.getTick() - start >= 21, "through four hoppers in " + (helper.getTick() - start) + " ticks"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY)
	public static void aPipeLosesNothingInAChestThatIsGone(GameTestHelper helper) {
		floor(helper);
		build(helper, 15, 3, 8, Blocks.CHEST.defaultBlockState());
		build(helper, 4, 3, 8, Blocks.STONE.defaultBlockState());
		IItemHandler pipe = pixels(helper).getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.EAST).orElseThrow(IllegalStateException::new);
		helper.assertTrue(pipe.insertItem(0, tiny(Items.DIAMOND, 2), false).isEmpty(), "does not go in");
		helper.assertValueEqual(inside(helper, 15, 3, 8).getItem(0).getCount(), 2, "in the chest");
		build(helper, 15, 3, 8, Blocks.AIR.defaultBlockState());
		helper.assertValueEqual(pipe.insertItem(0, tiny(Items.DIAMOND, 2), false).getCount(), 2, "given back");
		helper.assertTrue(pipe.extractItem(0, 1, false).isEmpty() && pipe.getStackInSlot(0).isEmpty(), "something is still in it");
		helper.succeed();
	}

	// Building

	private static PixelRegion region(GameTestHelper helper, int x, int y, int z) {
		return new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(x, y, z), 1);
	}

	/** A written sign and a named chest, put up by hand. */
	private static ServerPlayer signAndChest(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 8.5, 4.5);
		onFloor(helper, player, tiny(Items.OAK_SIGN, 1), 6.5, 8.5);
		LittleSigns.write(player, region(helper, 6, 0, 8), true, List.of("Tiny", "house", "", ""));
		ItemStack chest = tiny(Items.CHEST, 1);
		chest.set(DataComponents.CUSTOM_NAME, Component.literal("Buttons"));
		onFloor(helper, player, chest, 10.5, 8.5);
		check(helper, "as built");
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		return player;
	}

	private static void check(GameTestHelper helper, String when) {
		helper.assertValueEqual(pixels(helper).writing(PixelGrid.index(6, 0, 8)).front().getMessages(false).get(1).getString(), "house", "words " + when);
		Component name = inside(helper, 10, 0, 8).name();
		helper.assertValueEqual(name == null ? "" : name.getString(), "Buttons", "name " + when);
	}

	@GameTest(structure = EMPTY)
	public static void aMovedBuildKeepsItsWords(GameTestHelper helper) {
		signAndChest(helper);
		inside(helper, 10, 0, 8).setItem(0, tiny(Items.DIAMOND, 3));
		ServerLevel level = helper.getLevel();
		BlockPos pos = helper.absolutePos(BLOCK);
		ServerPlayer big = Testing.survivor(helper, new Vec3(0.5, 2.0, 0.5), Items.IRON_PICKAXE);
		big.getMainHandItem().enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
		big.gameMode.destroyBlock(pos);
		helper.assertBlockPresent(Blocks.AIR, BLOCK);
		List<ItemEntity> builds = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2.0), item -> item.getItem().is(DugBlock.ITEM.get()));
		helper.assertValueEqual(builds.size(), 1, "builds");
		helper.assertValueEqual(lying(helper, Items.DIAMOND).size(), 1, "what was in the chest");
		big.setItemInHand(InteractionHand.MAIN_HAND, builds.getFirst().getItem().copy());
		Testing.rightClick(big, Testing.hit(helper, BLOCK.below(), Direction.UP, 8, 16, 8));
		check(helper, "after moving it");
		helper.assertTrue(inside(helper, 10, 0, 8).isEmpty(), "the diamonds are there twice");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void undoingBringsBackTheWords(GameTestHelper helper) {
		ServerPlayer player = signAndChest(helper);
		PixelActions.remove(player, region(helper, 6, 0, 8));
		PixelActions.remove(player, region(helper, 10, 0, 8));
		helper.assertBlockPresent(Blocks.AIR, BLOCK);
		Testing.pickUp(player);
		ItemStack chest = player.getInventory().getNonEquipmentItems().stream().filter(stack -> TinyItem.blockOf(stack) == Blocks.CHEST).findFirst().orElse(ItemStack.EMPTY);
		helper.assertValueEqual(chest.getHoverName().getString(), "Buttons", "name of the item");
		PixelActions.undo(player);
		PixelActions.undo(player);
		check(helper, "after undoing");
		helper.assertTrue(player.getInventory().getNonEquipmentItems().stream().noneMatch(stack -> TinyItem.blockOf(stack) == Blocks.CHEST), "the chest is there twice");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aBuildOfOnlyABoxLeavesNoEmptyItem(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 8.5, 4.5);
		onFloor(helper, player, tiny(Items.SHULKER_BOX, 1), 8.5, 8.5);
		ServerLevel level = helper.getLevel();
		ServerPlayer big = Testing.survivor(helper, new Vec3(0.5, 2.0, 0.5), Items.IRON_PICKAXE);
		big.getMainHandItem().enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
		big.gameMode.destroyBlock(helper.absolutePos(BLOCK));
		helper.assertValueEqual(lying(helper, Items.SHULKER_BOX).size(), 1, "boxes");
		helper.assertTrue(lying(helper, DugBlock.ITEM.get()).isEmpty(), "an empty build");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void doorsHangWhereYouClick(GameTestHelper helper) {
		floor(helper);
		// Looking south, where west is to the right.
		ServerPlayer player = player(helper, 8.5, 4.5);
		onFloor(helper, player, tiny(Items.OAK_DOOR, 1), 4.2, 8.5);
		helper.assertValueEqual(at(helper, 4, 0, 8).getValue(DoorBlock.HINGE), DoorHingeSide.RIGHT, "clicked on the right");
		onFloor(helper, player, tiny(Items.OAK_DOOR, 1), 7.8, 8.5);
		helper.assertValueEqual(at(helper, 7, 0, 8).getValue(DoorBlock.HINGE), DoorHingeSide.LEFT, "clicked on the left");
		// The second of a pair opens the other way, on either side.
		onFloor(helper, player, tiny(Items.OAK_DOOR, 1), 6.2, 8.5);
		helper.assertValueEqual(at(helper, 6, 0, 8).getValue(DoorBlock.HINGE), DoorHingeSide.RIGHT, "to the right of another");
		onFloor(helper, player, tiny(Items.OAK_DOOR, 1), 12.8, 8.5);
		onFloor(helper, player, tiny(Items.OAK_DOOR, 1), 13.2, 8.5);
		helper.assertValueEqual(at(helper, 13, 0, 8).getValue(DoorBlock.HINGE), DoorHingeSide.LEFT, "to the left of another");
		// And a wall holds it, wherever the click was.
		build(helper, 10, 0, 11, Blocks.STONE.defaultBlockState());
		Testing.move(helper, player, Testing.pixel(BLOCK, 11.5, 0, 8.5));
		onFloor(helper, player, tiny(Items.OAK_DOOR, 1), 11.8, 11.5);
		helper.assertValueEqual(at(helper, 11, 0, 11).getValue(DoorBlock.HINGE), DoorHingeSide.RIGHT, "by a wall on the right");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void anvilsRodsAndSlabsGoDownAsBigOnesDo(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 8.5, 4.5);
		onFloor(helper, player, tiny(Items.ANVIL, 1), 4.5, 8.5);
		helper.assertValueEqual(at(helper, 4, 0, 8).getValue(BlockStateProperties.HORIZONTAL_FACING), Direction.WEST, "anvil");

		onFloor(helper, player, tiny(Items.END_ROD, 2), 6.5, 8.5);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 6.5, 1, 8.5));
		helper.assertValueEqual(at(helper, 6, 1, 8).getValue(BlockStateProperties.FACING), Direction.DOWN, "rod on a rod");

		onFloor(helper, player, tiny(Items.OAK_SLAB, 2), 8.5, 8.5);
		build(helper, 9, 0, 8, Blocks.STONE.defaultBlockState());
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.WEST, 9, 0.8, 8.5));
		helper.assertValueEqual(at(helper, 8, 0, 8).getValue(BlockStateProperties.SLAB_TYPE), SlabType.DOUBLE, "slab");
		helper.assertTrue(player.getMainHandItem().isEmpty(), "both used");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void littleStairsTakeWaterAndGiveItBack(GameTestHelper helper) {
		floor(helper);
		build(helper, 8, 0, 8, Blocks.OAK_STAIRS.defaultBlockState());
		ServerPlayer player = player(helper, 8.5, 5.5);
		Testing.hold(player, Items.WATER_BUCKET, 1);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 8.5, 1, 8.5));
		helper.assertTrue(at(helper, 8, 0, 8).is(Blocks.OAK_STAIRS) && at(helper, 8, 0, 8).getValue(BlockStateProperties.WATERLOGGED), "stays dry");
		helper.assertTrue(TinyItem.grow(player.getMainHandItem()).is(Items.BUCKET), "the bucket is still full");

		// Looks at it from right in front.
		player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, helper.absoluteVec(Testing.pixel(BLOCK, 8.5, 0.3, 8.5)));
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 8.5, 0.3, 8));
		helper.assertFalse(at(helper, 8, 0, 8).getValue(BlockStateProperties.WATERLOGGED), "still wet");
		helper.assertTrue(TinyItem.grow(player.getMainHandItem()).is(Items.WATER_BUCKET), "no water in the bucket");

		build(helper, 11, 0, 8, Blocks.CAMPFIRE.defaultBlockState());
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 11.5, 0.4, 8.5));
		helper.assertFalse(at(helper, 11, 0, 8).getValue(BlockStateProperties.LIT), "burns under water");
		helper.succeed();
	}

	// Looks

	@GameTest(structure = EMPTY)
	public static void whatIsSentIsSmallAndWhole(GameTestHelper helper) {
		floor(helper);
		BlockState[] materials = {
			Blocks.STONE.defaultBlockState(), Blocks.OAK_PLANKS.defaultBlockState(), Blocks.GLASS.defaultBlockState(), Blocks.AIR.defaultBlockState()
		};
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		BlockPos origin = helper.absolutePos(BLOCK).multiply(16);
		for (BlockPos at : BlockPos.betweenClosed(0, 0, 0, 15, 15, 15)) {
			pixels.set(origin.offset(at), Pixel.built(materials[(at.getX() / 5 + at.getY() / 3 + at.getZ() / 4) % 4]));
		}
		helper.assertTrue(pixels.write(), "could not build");
		CompoundTag sent = pixels(helper).getUpdateTag(helper.getLevel().registryAccess());
		helper.assertTrue(sent.sizeInBytes() < 2000, "sends " + sent.sizeInBytes() + " bytes");
		PixelBlockEntity received = new PixelBlockEntity(helper.absolutePos(BLOCK), pixels(helper).getBlockState());
		received.loadWithComponents(Testing.read(helper, sent));
		helper.assertValueEqual(received.grid().save(), pixels(helper).grid().save(), "what arrives");
		// On disk it stays as it was.
		helper.assertTrue(pixels(helper).saveWithoutMetadata(helper.getLevel().registryAccess()).getByteArray("pixels").orElseThrow().length == PixelGrid.VOLUME, "saved another way");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void mapsShowWhatWasDugInto(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.GRASS_BLOCK);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8.5, 16, 8.5), Items.IRON_SHOVEL);
		PixelActions.remove(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(3, 15, 3), 1));
		BlockPos pos = helper.absolutePos(BLOCK);
		helper.assertValueEqual(helper.getLevel().getBlockState(pos).getMapColor(helper.getLevel(), pos), MapColor.GRASS, "dug grass");
		helper.setBlock(BLOCK, Blocks.AIR);
		build(helper, 3, 0, 3, Blocks.STONE.defaultBlockState());
		helper.assertValueEqual(helper.getLevel().getBlockState(pos).getMapColor(helper.getLevel(), pos), MapColor.NONE, "one pixel");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void tinyThingsAreSeenFromAfar(GameTestHelper helper) {
		Chicken chicken = EntityTypes.CHICKEN.create(helper.getLevel(), EntitySpawnReason.COMMAND);
		TinyAnimals.shrink(chicken);
		Vec3 at = helper.absoluteVec(Vec3.atCenterOf(BLOCK));
		chicken.setPos(at);
		ItemEntity item = new ItemEntity(helper.getLevel(), at.x, at.y, at.z, tiny(Items.DIAMOND, 1));
		Entity cart = Littles.CART.get().create(helper.getLevel(), EntitySpawnReason.COMMAND);
		cart.setPos(at);
		helper.assertTrue(chicken.shouldRenderAtSqrDistance(25 * 25), "chicken");
		helper.assertTrue(item.shouldRenderAtSqrDistance(10 * 10), "item");
		helper.assertTrue(cart.shouldRenderAtSqrDistance(30 * 30), "cart");
		helper.assertFalse(cart.shouldRenderAtSqrDistance(60 * 60), "not from everywhere");
		helper.succeed();
	}
}
