package shrinkbeyond.dev;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ShulkerBoxSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.LittleContainer;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;

/** Little chests, barrels, shulker boxes and ender chests, and that nothing in them is ever lost or made twice. */
@GameTestNamespace(ShrinkBeyond.ID)
public class StorageTests {
	private static final String EMPTY = Testing.EMPTY;
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	private static final int TIMEOUT = 1200;

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static BlockPos first(GameTestHelper helper, BlockPos block) {
		BlockPos origin = helper.absolutePos(block);
		return new BlockPos(origin.getX() * 16, origin.getY() * 16, origin.getZ() * 16);
	}

	private static void set(GameTestHelper helper, BlockPos block, int x, int y, int z, Pixel pixel) {
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		pixels.set(first(helper, block).offset(x, y, z), pixel);
		pixels.updateNeighbours();
		helper.assertTrue(pixels.write(), "could not build");
	}

	private static void build(GameTestHelper helper, int x, int y, int z, BlockState state) {
		set(helper, BLOCK, x, y, z, Pixel.built(state));
	}

	private static BlockState at(GameTestHelper helper, BlockPos block, int x, int y, int z) {
		return Pixels.read(helper.getLevel(), helper.absolutePos(block)).get(x, y, z);
	}

	private static BlockState at(GameTestHelper helper, int x) {
		return at(helper, BLOCK, x, 0, 8);
	}

	private static LittleContainer inside(GameTestHelper helper, BlockPos block, int x, int y, int z) {
		PixelBlockEntity pixels = (PixelBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(block));
		return pixels.container(PixelGrid.index(x, y, z));
	}

	private static LittleContainer inside(GameTestHelper helper, int x) {
		return inside(helper, BLOCK, x, 0, 8);
	}

	private static ItemStack tiny(Item item, int count) {
		return TinyItem.shrink(new ItemStack(item, count));
	}

	private static List<ItemEntity> items(GameTestHelper helper) {
		return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(1.5));
	}

	/** How many of these tiny things lie around or are carried. */
	private static int found(GameTestHelper helper, ServerPlayer player, Item item) {
		ItemStack wanted = tiny(item, 1);
		int lying = items(helper).stream().map(ItemEntity::getItem)
			.filter(stack -> ItemStack.isSameItemSameComponents(stack, wanted)).mapToInt(ItemStack::getCount).sum();
		return lying + player.getInventory().getNonEquipmentItems().stream()
			.filter(stack -> ItemStack.isSameItemSameComponents(stack, wanted)).mapToInt(ItemStack::getCount).sum();
	}

	/** Every shulker box there is as an item, lying around or carried. */
	private static List<ItemStack> boxes(GameTestHelper helper, ServerPlayer player) {
		return java.util.stream.Stream.concat(items(helper).stream().map(ItemEntity::getItem), player.getInventory().getNonEquipmentItems().stream())
			.filter(stack -> TinyItem.grow(stack).is(Items.SHULKER_BOX))
			.toList();
	}

	private static ServerPlayer player(GameTestHelper helper) {
		return Testing.tiny(helper, Testing.pixel(BLOCK, 4.5, 0, 6.0), Items.AIR);
	}

	/** Places what is in hand on the floor at this spot of the row along the middle of the block. */
	private static void place(GameTestHelper helper, ServerPlayer player, ItemStack held, int x) {
		player.setItemInHand(InteractionHand.MAIN_HAND, held);
		Testing.rightClick(player, Testing.hit(helper, BLOCK.below(), Direction.UP, x + 0.5, 16, 8.5));
	}

	private static void click(GameTestHelper helper, ServerPlayer player, int x) {
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, x + 0.5, 0.8, 8.5));
	}

	private static void dig(GameTestHelper helper, ServerPlayer player, int x) {
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(x, 0, 8), 1));
	}

	private static ItemStack fullBox() {
		ItemStack box = new ItemStack(Items.SHULKER_BOX);
		box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(tiny(Items.DIAMOND, 5))));
		box.set(DataComponents.CUSTOM_NAME, Component.literal("Hoard"));
		return TinyItem.shrink(box);
	}

	private static void assertWholeBox(GameTestHelper helper, ServerPlayer player) {
		List<ItemStack> boxes = boxes(helper, player);
		helper.assertValueEqual(boxes.size(), 1, "shulker boxes");
		ItemStack box = boxes.getFirst();
		helper.assertTrue(TinyItem.isTiny(box) && box.getCount() == 1, "not one tiny box: " + box);
		ItemContainerContents contents = box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
		helper.assertValueEqual(contents.nonEmptyItemCopyStream().mapToInt(ItemStack::getCount).sum(), 5, "diamonds in the box");
		helper.assertValueEqual(box.getHoverName().getString().contains("Hoard"), true, "name kept");
		helper.assertValueEqual(found(helper, player, Items.DIAMOND), 0, "diamonds outside the box");
	}

	// Chests and barrels

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void tinyPlayersKeepThingsInALittleChest(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		place(helper, player, tiny(Items.CHEST, 1), 4);
		helper.assertTrue(at(helper, 4).is(Blocks.CHEST), "no chest");
		helper.assertValueEqual(at(helper, 4).getValue(ChestBlock.FACING), Direction.NORTH, "facing back at the player");
		click(helper, player, 4);
		helper.assertTrue(player.containerMenu instanceof ChestMenu menu && menu.getRowCount() == 3, "it did not open");
		helper.assertTrue(player.containerMenu.stillValid(player), "shuts at once");
		helper.assertFalse(player.containerMenu.getSlot(0).mayPlace(new ItemStack(Items.STICK)), "took a big thing");
		player.getInventory().setItem(10, tiny(Items.STICK, 7));
		player.getInventory().setItem(11, new ItemStack(Items.APPLE, 3));
		// Shift click: the first row of the inventory is after the chest.
		player.containerMenu.clicked(27 + 1, 0, ContainerInput.QUICK_MOVE, player);
		player.containerMenu.clicked(27 + 2, 0, ContainerInput.QUICK_MOVE, player);
		helper.assertValueEqual(inside(helper, 4).getItem(0).getCount(), 7, "sticks in the chest");
		helper.assertValueEqual(player.getInventory().getItem(11).getCount(), 3, "big apples stayed with the player");
		player.closeContainer();

		dig(helper, player, 4);
		helper.assertTrue(at(helper, 4).isAir(), "chest still there");
		helper.assertValueEqual(found(helper, player, Items.STICK), 7, "sticks out of the broken chest");
		helper.assertValueEqual(found(helper, player, Items.CHEST), 1, "the chest itself");
		PixelActions.undo(player);
		helper.assertValueEqual(found(helper, player, Items.STICK), 7, "sticks after undoing");
		helper.assertTrue(at(helper, 4).is(Blocks.CHEST) && inside(helper, 4).isEmpty(), "an empty chest came back");
		helper.assertValueEqual(found(helper, player, Items.CHEST), 0, "and the item went");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void twoLittleChestsAreADoubleOne(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		place(helper, player, tiny(Items.CHEST, 1), 4);
		place(helper, player, tiny(Items.CHEST, 1), 5);
		helper.assertValueEqual(at(helper, 4).getValue(ChestBlock.TYPE), ChestType.LEFT, "left half");
		helper.assertValueEqual(at(helper, 5).getValue(ChestBlock.TYPE), ChestType.RIGHT, "right half");
		click(helper, player, 4);
		helper.assertTrue(player.containerMenu instanceof ChestMenu menu && menu.getRowCount() == 6, "not six rows");
		player.containerMenu.getSlot(0).set(tiny(Items.STICK, 2));
		player.containerMenu.getSlot(27).set(tiny(Items.DIAMOND, 3));
		helper.assertValueEqual(inside(helper, 5).getItem(0).getCount(), 2, "the right half comes first");
		helper.assertValueEqual(inside(helper, 4).getItem(0).getCount(), 3, "the left half second");

		dig(helper, player, 5);
		helper.assertValueEqual(found(helper, player, Items.STICK), 2, "what was in the dug half");
		helper.assertValueEqual(inside(helper, 4).getItem(0).getCount(), 3, "the other half keeps its own");
		helper.assertValueEqual(at(helper, 4).getValue(ChestBlock.TYPE), ChestType.SINGLE, "single again");
		helper.assertFalse(player.containerMenu.stillValid(player), "the screen stays open on half a chest");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleCopperChestsKeepTheirThingsWhenTheyChange(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		place(helper, player, tiny(Blocks.COPPER_CHEST.waxed().exposed().asItem(), 1), 4);
		inside(helper, 4).setItem(0, tiny(Items.DIAMOND, 3));
		// A weathered one joins it. Both are as little weathered as the first and not waxed any more.
		place(helper, player, tiny(Blocks.COPPER_CHEST.weathering().weathered().asItem(), 1), 5);
		Block exposed = Blocks.COPPER_CHEST.weathering().exposed();
		for (int x = 4; x < 6; x++) {
			helper.assertTrue(at(helper, x).is(exposed) && at(helper, x).getValue(ChestBlock.TYPE) == (x == 4 ? ChestType.LEFT : ChestType.RIGHT), "joined as " + at(helper, 4) + " and " + at(helper, 5));
		}
		inside(helper, 5).setItem(0, tiny(Items.STICK, 2));
		// Scraping one half does it to both.
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.IRON_AXE, 1));
		player.setShiftKeyDown(true);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 4.5, 0.8, 8.5));
		player.setShiftKeyDown(false);
		for (int x = 4; x < 6; x++) {
			helper.assertTrue(at(helper, x).is(Blocks.COPPER_CHEST.weathering().unaffected()), "not scraped: " + at(helper, x));
		}
		helper.assertValueEqual(inside(helper, 4).getItem(0).getCount(), 3, "diamonds in it");
		helper.assertValueEqual(inside(helper, 5).getItem(0).getCount(), 2, "sticks in it");
		player.getInventory().clearContent();
		helper.assertValueEqual(found(helper, player, Items.DIAMOND) + found(helper, player, Items.STICK), 0, "things that fell out");
		click(helper, player, 4);
		helper.assertTrue(player.containerMenu instanceof ChestMenu menu && menu.getRowCount() == 6, "not six rows");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aCoveredChestStaysShutButABarrelOpens(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		place(helper, player, tiny(Items.CHEST, 1), 4);
		place(helper, player, tiny(Items.BARREL, 1), 6);
		helper.assertValueEqual(at(helper, 6).getValue(BarrelBlock.FACING), Direction.NORTH, "barrel facing back at the player");
		build(helper, 4, 1, 8, Blocks.STONE.defaultBlockState());
		build(helper, 6, 1, 8, Blocks.STONE.defaultBlockState());
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 4.5, 0.5, 8.1));
		helper.assertTrue(player.containerMenu == player.inventoryMenu, "opened under stone");
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 6.5, 0.5, 8.0));
		helper.assertTrue(player.containerMenu instanceof ChestMenu, "the barrel did not open");
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 6).getValue(BarrelBlock.OPEN), "barrel looks shut"))
			.thenExecute(player::closeContainer)
			.thenWaitUntil(() -> helper.assertFalse(at(helper, 6).getValue(BarrelBlock.OPEN), "barrel looks open"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void whatBreaksABlockOfPixelsSpillsLittleChests(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		for (int x = 0; x < 16; x++) {
			set(helper, BLOCK, x, 0, 4, Pixel.natural(Blocks.STONE.defaultBlockState()));
		}
		build(helper, 4, 0, 8, Blocks.CHEST.defaultBlockState());
		build(helper, 6, 0, 8, Blocks.BARREL.defaultBlockState());
		build(helper, 8, 0, 8, Blocks.SHULKER_BOX.defaultBlockState());
		inside(helper, 4).setItem(0, tiny(Items.STICK, 4));
		inside(helper, 6).setItem(0, tiny(Items.APPLE, 6));
		inside(helper, 8).setItem(0, tiny(Items.DIAMOND, 5));
		inside(helper, 8).fillFrom(TinyItem.grow(fullBox()));
		// As an explosion or a giant does it: the drops of the block, and then it is gone.
		helper.getLevel().destroyBlock(helper.absolutePos(BLOCK), true);
		helper.assertValueEqual(found(helper, player, Items.STICK), 4, "sticks");
		helper.assertValueEqual(found(helper, player, Items.APPLE), 6, "apples");
		assertWholeBox(helper, player);
		helper.assertValueEqual(found(helper, player, Items.CHEST), 1, "chest");
		helper.assertValueEqual(found(helper, player, Items.BARREL), 1, "barrel");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aFallingBlockTakesItsLittleChestAlong(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		BlockPos up = BLOCK.above(2);
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				for (int y = 0; y < 8; y++) {
					pixels.set(first(helper, up).offset(x, y, z), Pixel.natural(Blocks.SAND.defaultBlockState()));
				}
			}
		}
		pixels.set(first(helper, up).offset(4, 8, 8), Pixel.built(Blocks.CHEST.defaultBlockState()));
		pixels.set(first(helper, up).offset(6, 8, 8), Pixel.built(Blocks.SHULKER_BOX.defaultBlockState()));
		helper.assertTrue(pixels.write(), "could not build");
		inside(helper, up, 4, 8, 8).setItem(0, tiny(Items.STICK, 4));
		inside(helper, up, 6, 8, 8).setItem(0, tiny(Items.DIAMOND, 5));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(helper.getLevel().getBlockEntity(helper.absolutePos(BLOCK)) instanceof PixelBlockEntity, "not landed"))
			.thenExecute(() -> {
				helper.assertValueEqual(inside(helper, BLOCK, 4, 8, 8).getItem(0).getCount(), 4, "sticks still in the chest");
				helper.assertValueEqual(inside(helper, BLOCK, 6, 8, 8).getItem(0).getCount(), 5, "diamonds still in the box");
				helper.assertValueEqual(found(helper, player, Items.STICK), 0, "sticks outside");
				helper.assertValueEqual(boxes(helper, player).size(), 0, "boxes outside");
			})
			.thenSucceed();
	}

	// Shulker boxes

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aTinyShulkerBoxKeepsWhatIsInIt(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		place(helper, player, fullBox(), 4);
		helper.assertTrue(at(helper, 4).is(Blocks.SHULKER_BOX), "no box");
		helper.assertTrue(player.getMainHandItem().isEmpty(), "still in hand");
		helper.assertValueEqual(inside(helper, 4).getItem(0).getCount(), 5, "diamonds inside");
		// Undoing the placing would hand the box back and drop it too, so it cannot be done.
		PixelActions.undo(player);
		helper.assertValueEqual(boxes(helper, player).size(), 0, "boxes after undoing");
		click(helper, player, 4);
		helper.assertTrue(player.containerMenu instanceof ChestMenu, "it did not open");
		helper.assertValueEqual(player.containerMenu.getSlot(0).getItem().getCount(), 5, "diamonds shown");
		helper.assertFalse(player.containerMenu.getSlot(1).mayPlace(tiny(Items.SHULKER_BOX, 1)), "a box in a box");
		player.closeContainer();

		dig(helper, player, 4);
		assertWholeBox(helper, player);
		PixelActions.undo(player);
		assertWholeBox(helper, player);
		helper.assertTrue(at(helper, 4).isAir(), "a box came back too");
		helper.succeed();
	}

	/** Its lid needs room, also when a big block is in the way of it. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aTinyShulkerBoxStaysShutUnderABigFurnace(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		build(helper, 4, 15, 8, Blocks.SHULKER_BOX.defaultBlockState());
		helper.setBlock(BLOCK.above(), Blocks.FURNACE);
		Testing.move(helper, player, Testing.pixel(BLOCK, 4.5, 13, 6.0));
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 4.5, 15.5, 8.0));
		helper.assertFalse(player.containerMenu instanceof ChestMenu, "it opened into the furnace");
		helper.setBlock(BLOCK.above(), Blocks.AIR);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 4.5, 15.5, 8.0));
		helper.assertTrue(player.containerMenu instanceof ChestMenu, "it did not open");
		player.closeContainer();
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void onlyAnEmptyBigShulkerBoxGoesDownLittle(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		place(helper, player, TinyItem.grow(fullBox()), 4);
		helper.assertTrue(at(helper, 4).isAir() && !player.getMainHandItem().isEmpty(), "a full big box went down little");
		place(helper, player, new ItemStack(Items.SHULKER_BOX), 4);
		helper.assertTrue(at(helper, 4).is(Blocks.SHULKER_BOX), "an empty one did not");
		helper.assertFalse(new ShulkerBoxSlot(new SimpleContainer(1), 0, 0, 0).mayPlace(fullBox()), "a tiny box in a big box");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittlePistonKnocksOutOneFullShulkerBox(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		place(helper, player, fullBox(), 4);
		build(helper, 3, 0, 8, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> build(helper, 2, 0, 8, Blocks.REDSTONE_BLOCK.defaultBlockState()))
			.thenWaitUntil(() -> helper.assertFalse(at(helper, 4).is(Blocks.SHULKER_BOX), "not pushed"))
			.thenIdle(20)
			.thenExecute(() -> assertWholeBox(helper, player))
			.thenSucceed();
	}

	// Machines

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleHopperFillsBothHalvesOfADoubleChest(GameTestHelper helper) {
		floor(helper);
		BlockState chest = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH);
		build(helper, 4, 0, 8, chest.setValue(ChestBlock.TYPE, ChestType.LEFT));
		build(helper, 5, 0, 8, chest.setValue(ChestBlock.TYPE, ChestType.RIGHT));
		for (int slot = 0; slot < 27; slot++) {
			inside(helper, 5).setItem(slot, tiny(Items.STICK, 64));
		}
		build(helper, 5, 1, 8, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
		inside(helper, BLOCK, 5, 1, 8).setItem(0, tiny(Items.DIAMOND, 2));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertValueEqual(inside(helper, 4).getItem(0).getCount(), 2, "diamonds in the other half"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleComparatorReadsAChest(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, 0, 8, Blocks.BARREL.defaultBlockState());
		build(helper, 5, 0, 8, Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.WEST));
		build(helper, 6, 0, 8, Blocks.REDSTONE_LAMP.defaultBlockState());
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				helper.assertFalse(at(helper, 6).getValue(RedstoneLampBlock.LIT), "lit by an empty barrel");
				inside(helper, 4).setItem(0, tiny(Items.STICK, 64));
			})
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 6).getValue(RedstoneLampBlock.LIT), "lamp dark"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleTrappedChestGivesPowerWhileOpen(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		place(helper, player, tiny(Items.TRAPPED_CHEST, 1), 4);
		build(helper, 5, 0, 8, Blocks.REDSTONE_LAMP.defaultBlockState());
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				helper.assertFalse(at(helper, 5).getValue(RedstoneLampBlock.LIT), "lit while shut");
				click(helper, player, 4);
			})
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 5).getValue(RedstoneLampBlock.LIT), "lamp dark"))
			.thenExecute(player::closeContainer)
			.thenWaitUntil(() -> helper.assertFalse(at(helper, 5).getValue(RedstoneLampBlock.LIT), "lamp stays lit"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleEnderChestIsYourEnderChest(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		player.getEnderChestInventory().setItem(3, new ItemStack(Items.EMERALD, 2));
		place(helper, player, tiny(Items.ENDER_CHEST, 1), 4);
		helper.assertTrue(at(helper, 4).is(Blocks.ENDER_CHEST), "no ender chest");
		click(helper, player, 4);
		helper.assertTrue(player.containerMenu instanceof ChestMenu, "it did not open");
		helper.assertTrue(player.containerMenu.getSlot(3).getItem().is(Items.EMERALD), "not your own things");
		helper.assertFalse(player.containerMenu.getSlot(0).mayPlace(new ItemStack(Items.STICK)), "took a big thing");
		player.containerMenu.getSlot(0).set(tiny(Items.STICK, 1));
		helper.assertTrue(TinyItem.isTiny(player.getEnderChestInventory().getItem(0)), "the stick is not in there");
		helper.succeed();
	}
}
