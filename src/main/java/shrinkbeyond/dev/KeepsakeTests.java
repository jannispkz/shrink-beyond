package shrinkbeyond.dev;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.Bees;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.LecternMenu;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.CopperBulbBlock;
import net.minecraft.world.level.block.CopperGolemStatueBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.ShelfBlock;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BannerPatterns;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.PotDecorations;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.block.state.properties.SideChainPart;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.Saving;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.circuit.Hidden;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.LittleContainer;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;

/** Little banners, heads, pots, hives, lecterns and bookshelves, and that what is theirs is never lost or made twice. */
@GameTestNamespace(ShrinkBeyond.ID)
public class KeepsakeTests {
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

	private static BlockPos first(GameTestHelper helper) {
		BlockPos origin = helper.absolutePos(BLOCK);
		return new BlockPos(origin.getX() * 16, origin.getY() * 16, origin.getZ() * 16);
	}

	private static void set(GameTestHelper helper, int x, int y, int z, BlockState state) {
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		pixels.set(first(helper).offset(x, y, z), Pixel.built(state));
		pixels.updateNeighbours();
		helper.assertTrue(pixels.write(), "could not build");
	}

	private static BlockState at(GameTestHelper helper, int x, int y, int z) {
		return Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).get(x, y, z);
	}

	private static BlockState at(GameTestHelper helper, int x) {
		return at(helper, x, 0, 8);
	}

	private static PixelBlockEntity pixels(GameTestHelper helper) {
		return (PixelBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(BLOCK));
	}

	private static ItemStack kept(GameTestHelper helper, int x) {
		return pixels(helper).keepsakes().shown(PixelGrid.index(x, 0, 8));
	}

	private static LittleContainer inside(GameTestHelper helper, int x) {
		return pixels(helper).container(PixelGrid.index(x, 0, 8));
	}

	private static ItemStack tiny(Item item, int count) {
		return TinyItem.shrink(new ItemStack(item, count));
	}

	private static ServerPlayer player(GameTestHelper helper) {
		return Testing.tiny(helper, Testing.pixel(BLOCK, 4.5, 0, 6.0), Items.AIR);
	}

	private static void place(GameTestHelper helper, ServerPlayer player, ItemStack held, int x) {
		player.setItemInHand(InteractionHand.MAIN_HAND, held);
		Testing.rightClick(player, Testing.hit(helper, BLOCK.below(), Direction.UP, x + 0.5, 16, 8.5));
	}

	private static void click(GameTestHelper helper, ServerPlayer player, ItemStack held, int x) {
		player.setItemInHand(InteractionHand.MAIN_HAND, held);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, x + 0.5, 0.8, 8.5));
	}

	/** Clicks the front of a little bookshelf, which faces north, at a spot given within its pixel. */
	private static void clickFront(GameTestHelper helper, ServerPlayer player, ItemStack held, int x, double across, double up) {
		player.setItemInHand(InteractionHand.MAIN_HAND, held);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, x + across, up, 8.0));
	}

	private static void dig(GameTestHelper helper, ServerPlayer player, ItemStack tool, int x) {
		player.setItemInHand(InteractionHand.MAIN_HAND, tool);
		// Digging one after another in a test looks too quick.
		helper.assertTrue(PixelActions.remove(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(x, 0, 8), 1)), "not dug");
	}

	/** Every tiny one of these there is, lying around or carried. */
	private static List<ItemStack> all(GameTestHelper helper, ServerPlayer player, Item item) {
		return java.util.stream.Stream.concat(
				helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(1.5)).stream().map(ItemEntity::getItem),
				player.getInventory().getNonEquipmentItems().stream())
			.filter(stack -> TinyItem.isTiny(stack) && TinyItem.grow(stack).is(item))
			.toList();
	}

	private static int count(GameTestHelper helper, ServerPlayer player, Item item) {
		return all(helper, player, item).stream().mapToInt(ItemStack::getCount).sum();
	}

	private static Optional<ItemStackTemplate> side(Item item) {
		return Optional.of(new ItemStackTemplate(item));
	}

	/** Saves the block and reads it back into a fresh one, the way closing and opening the world does. */
	private static PixelBlockEntity reloaded(GameTestHelper helper) {
		PixelBlockEntity old = pixels(helper);
		CompoundTag saved = old.saveWithoutMetadata(helper.getLevel().registryAccess());
		PixelBlockEntity fresh = new PixelBlockEntity(old.getBlockPos(), old.getBlockState());
		fresh.loadWithComponents(Testing.read(helper, saved));
		return fresh;
	}

	private static <T> ItemStack with(Item item, DataComponentType<T> type, T value) {
		ItemStack stack = new ItemStack(item);
		stack.set(type, value);
		return TinyItem.shrink(stack);
	}

	private static ItemStack banner(GameTestHelper helper) {
		BannerPatternLayers layers = new BannerPatternLayers.Builder()
			.add(helper.getLevel().registryAccess().lookupOrThrow(Registries.BANNER_PATTERN).getOrThrow(BannerPatterns.STRIPE_BOTTOM), DyeColor.BLUE)
			.build();
		ItemStack banner = with(Items.BANNER.pick(DyeColor.RED), DataComponents.BANNER_PATTERNS, layers);
		banner.set(DataComponents.CUSTOM_NAME, Component.literal("Flag"));
		return banner;
	}

	private static ItemStack book() {
		return with(Items.WRITTEN_BOOK, DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
			Filterable.passThrough("Tales"), "tester", 0,
			List.of(Filterable.passThrough(Component.literal("one")), Filterable.passThrough(Component.literal("two")),
				Filterable.passThrough(Component.literal("three"))),
			true));
	}

	// Banners and heads

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleBannerKeepsItsPatterns(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		ItemStack banner = banner(helper);
		place(helper, player, banner.copy(), 4);
		helper.assertTrue(at(helper, 4).is(Blocks.BANNER.pick(DyeColor.RED)), "no banner: " + at(helper, 4));
		helper.assertTrue(player.getMainHandItem().isEmpty(), "banner not used up");
		helper.assertTrue(kept(helper, 4).get(DataComponents.BANNER_PATTERNS) != null
			&& kept(helper, 4).get(DataComponents.BANNER_PATTERNS).layers().size() == 1, "patterns not shown: " + kept(helper, 4));
		helper.assertTrue(pixels(helper).getUpdateTag(helper.getLevel().registryAccess()).contains("keepsakes"), "players are not told");
		helper.assertValueEqual(reloaded(helper).keepsakes().shown(PixelGrid.index(4, 0, 8)).get(DataComponents.BANNER_PATTERNS),
			TinyItem.grow(banner).get(DataComponents.BANNER_PATTERNS), "patterns after saving");

		dig(helper, player, ItemStack.EMPTY, 4);
		List<ItemStack> back = all(helper, player, Items.BANNER.pick(DyeColor.RED));
		helper.assertValueEqual(count(helper, player, Items.BANNER.pick(DyeColor.RED)), 1, "banners back");
		helper.assertTrue(ItemStack.isSameItemSameComponents(back.getFirst(), banner), "not the same banner: " + back.getFirst().getComponentsPatch() + " instead of " + tiny(Items.BEEHIVE, 1).getComponentsPatch());
		PixelActions.undo(player);
		helper.assertValueEqual(count(helper, player, Items.BANNER.pick(DyeColor.RED)), 1, "undo made another");
		helper.assertTrue(at(helper, 4).isAir(), "undo brought it back too");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleBannerOnAWallFallsWithWhatHoldsIt(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		set(helper, 4, 0, 9, Blocks.STONE.defaultBlockState());
		set(helper, 4, 1, 9, Blocks.STONE.defaultBlockState());
		player.setItemInHand(InteractionHand.MAIN_HAND, banner(helper));
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 4.5, 1.5, 9.0));
		helper.assertTrue(at(helper, 4, 1, 8).is(Blocks.WALL_BANNER.pick(DyeColor.RED)), "no wall banner: " + at(helper, 4, 1, 8));
		PixelActions.remove(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(4, 1, 9), 1));
		helper.succeedWhen(() -> {
			helper.assertTrue(at(helper, 4, 1, 8).isAir(), "still hanging");
			List<ItemStack> back = all(helper, player, Items.BANNER.pick(DyeColor.RED));
			helper.assertTrue(back.size() == 1 && back.getFirst().has(DataComponents.CUSTOM_NAME), "banner not back as it was: " + back);
		});
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleHeadKeepsItsNameAndGivesANoteBlockItsVoice(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		set(helper, 4, 0, 8, Blocks.NOTE_BLOCK.defaultBlockState());
		ItemStack skull = with(Items.SKELETON_SKULL, DataComponents.CUSTOM_NAME, Component.literal("Bob"));
		player.setItemInHand(InteractionHand.MAIN_HAND, skull.copy());
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 4.5, 1.0, 8.5));
		helper.assertTrue(at(helper, 4, 1, 8).is(Blocks.SKELETON_SKULL), "no head: " + at(helper, 4, 1, 8));

		place(helper, player, tiny(Items.CREEPER_HEAD, 1), 6);
		helper.assertTrue(at(helper, 6).is(Blocks.CREEPER_HEAD), "no creeper head");
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.CREEPER_HEAD, 1));
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 6.5, 0.2, 8.4));

		helper.startSequence()
			.thenWaitUntil(() -> {
				ServerLevel hidden = Circuits.ready(helper.getLevel(), helper.absolutePos(BLOCK), PixelGrid.index(4, 0, 8));
				helper.assertTrue(hidden != null, "not looked after yet");
				BlockState note = hidden.getBlockState(Hidden.of(helper.getLevel().dimension(), helper.absolutePos(BLOCK), PixelGrid.index(4, 0, 8)));
				helper.assertTrue(note.is(Blocks.NOTE_BLOCK) && note.getValue(NoteBlock.INSTRUMENT) == NoteBlockInstrument.SKELETON, "voice: " + note);
			})
			.thenExecute(() -> {
				PixelActions.remove(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(4, 1, 8), 1));
				List<ItemStack> back = all(helper, player, Items.SKELETON_SKULL);
				helper.assertTrue(back.size() == 1 && ItemStack.isSameItemSameComponents(back.getFirst(), skull), "head not back as it was: " + back);
			})
			.thenSucceed();
	}

	// Pots

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittlePotTakesThingsAndKeepsItsSides(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		PotDecorations sides = new PotDecorations(side(Items.ANGLER_POTTERY_SHERD), side(Items.BRICK), side(Items.BRICK), side(Items.SKULL_POTTERY_SHERD));
		ItemStack pot = with(Items.DECORATED_POT, DataComponents.POT_DECORATIONS, sides);
		place(helper, player, pot.copy(), 4);
		helper.assertTrue(at(helper, 4).is(Blocks.DECORATED_POT), "no pot");
		helper.assertValueEqual(kept(helper, 4).get(DataComponents.POT_DECORATIONS), sides, "sides");

		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.DIAMOND, 3));
		for (int i = 0; i < 2; i++) {
			Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 4.5, 0.8, 8.5));
		}
		helper.assertValueEqual(inside(helper, 4).getItem(0).getCount(), 2, "diamonds in the pot");
		helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "diamonds left in hand");
		// Not something else, and nothing big.
		click(helper, player, tiny(Items.STICK, 1), 4);
		click(helper, player, new ItemStack(Items.DIAMOND), 4);
		helper.assertValueEqual(inside(helper, 4).getItem(0).getCount(), 2, "only more of the same");
		click(helper, player, ItemStack.EMPTY, 4);
		helper.assertTrue(player.containerMenu == player.inventoryMenu, "a pot has no screen");
		helper.assertValueEqual(reloaded(helper).container(PixelGrid.index(4, 0, 8)).getItem(0).getCount(), 2, "diamonds after saving");

		dig(helper, player, ItemStack.EMPTY, 4);
		helper.assertValueEqual(count(helper, player, Items.DIAMOND), 2, "diamonds out of the broken pot");
		List<ItemStack> back = all(helper, player, Items.DECORATED_POT);
		helper.assertTrue(back.size() == 1 && ItemStack.isSameItemSameComponents(back.getFirst(), pot), "pot not back as it was: " + back);
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aToolShattersALittlePot(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		PotDecorations sides = new PotDecorations(side(Items.ANGLER_POTTERY_SHERD), side(Items.BRICK), side(Items.BRICK), side(Items.SKULL_POTTERY_SHERD));
		place(helper, player, with(Items.DECORATED_POT, DataComponents.POT_DECORATIONS, sides), 4);
		dig(helper, player, tiny(Items.IRON_PICKAXE, 1), 4);
		helper.assertValueEqual(count(helper, player, Items.DECORATED_POT), 0, "pot");
		helper.assertValueEqual(count(helper, player, Items.ANGLER_POTTERY_SHERD), 1, "angler sherd");
		helper.assertValueEqual(count(helper, player, Items.SKULL_POTTERY_SHERD), 1, "skull sherd");
		helper.assertValueEqual(count(helper, player, Items.BRICK), 2, "bricks");
		helper.succeed();
	}

	// Bookshelves

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void booksGoIntoTheSlotOfALittleBookshelfThatWasClicked(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		place(helper, player, tiny(Items.CHISELED_BOOKSHELF, 1), 4);
		helper.assertTrue(at(helper, 4).is(Blocks.CHISELED_BOOKSHELF), "no bookshelf");

		// The top left slot and the bottom right one, as seen from the front.
		clickFront(helper, player, tiny(Items.BOOK, 2), 4, 0.8, 0.75);
		clickFront(helper, player, book(), 4, 0.2, 0.25);
		helper.assertTrue(at(helper, 4).getValue(ChiseledBookShelfBlock.SLOT_OCCUPIED_PROPERTIES.get(0)), "top left not shown");
		helper.assertTrue(at(helper, 4).getValue(ChiseledBookShelfBlock.SLOT_OCCUPIED_PROPERTIES.get(5)), "bottom right not shown");
		helper.assertTrue(TinyItem.grow(inside(helper, 4).getItem(5)).is(Items.WRITTEN_BOOK), "wrong slot");
		PixelBlockEntity fresh = reloaded(helper);
		helper.assertTrue(TinyItem.grow(fresh.container(PixelGrid.index(4, 0, 8)).getItem(5)).is(Items.WRITTEN_BOOK), "book after saving");

		clickFront(helper, player, ItemStack.EMPTY, 4, 0.2, 0.25);
		helper.assertTrue(player.getInventory().getNonEquipmentItems().stream().anyMatch(stack -> ItemStack.isSameItemSameComponents(stack, book())), "book not taken");
		helper.assertFalse(at(helper, 4).getValue(ChiseledBookShelfBlock.SLOT_OCCUPIED_PROPERTIES.get(5)), "slot still shown full");

		player.getInventory().clearContent();
		dig(helper, player, ItemStack.EMPTY, 4);
		helper.assertValueEqual(count(helper, player, Items.BOOK), 1, "the book in it");
		helper.assertValueEqual(count(helper, player, Items.CHISELED_BOOKSHELF), 1, "the shelf");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void hoppersFillALittleBookshelfAndAComparatorReadsIt(GameTestHelper helper) {
		floor(helper);
		set(helper, 4, 0, 8, Blocks.CHISELED_BOOKSHELF.defaultBlockState());
		set(helper, 4, 0, 7, Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.SOUTH));
		set(helper, 4, 0, 6, Blocks.REDSTONE_LAMP.defaultBlockState());
		set(helper, 4, 1, 8, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
		LittleContainer hopper = pixels(helper).container(PixelGrid.index(4, 1, 8));
		hopper.setItem(0, tiny(Items.BOOK, 2));
		hopper.setItem(1, tiny(Items.STICK, 1));
		helper.succeedWhen(() -> {
			helper.assertTrue(at(helper, 4).getValue(ChiseledBookShelfBlock.SLOT_OCCUPIED_PROPERTIES.get(1)), "second book not there");
			helper.assertValueEqual(inside(helper, 4).getItem(0).getCount(), 1, "one book to a slot");
			helper.assertTrue(inside(helper, 4).getItem(2).isEmpty(), "a stick got in");
			helper.assertTrue(at(helper, 4, 0, 6).getValue(RedstoneLampBlock.LIT), "comparator sees nothing");
		});
	}

	// Lecterns

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void tinyPlayersReadABookOnALittleLectern(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		place(helper, player, tiny(Items.LECTERN, 1), 4);
		helper.assertTrue(at(helper, 4).is(Blocks.LECTERN), "no lectern");
		set(helper, 5, 0, 8, Blocks.COPPER_BULB.weathering().unaffected().defaultBlockState());
		set(helper, 3, 0, 8, Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.EAST));
		set(helper, 2, 0, 8, Blocks.REDSTONE_LAMP.defaultBlockState());

		click(helper, player, book(), 4);
		helper.assertTrue(at(helper, 4).getValue(LecternBlock.HAS_BOOK), "no book on it");
		helper.assertTrue(player.getMainHandItem().isEmpty(), "book not used up");
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 2).getValue(RedstoneLampBlock.LIT), "comparator sees no book"))
			.thenExecute(() -> {
				click(helper, player, ItemStack.EMPTY, 4);
				helper.assertTrue(player.containerMenu instanceof LecternMenu, "no lectern screen");
				helper.assertTrue(player.containerMenu.stillValid(player), "shuts at once");
				LecternMenu menu = (LecternMenu) player.containerMenu;
				helper.assertTrue(ItemStack.isSameItemSameComponents(menu.getBook(), book())
					|| menu.getBook().has(DataComponents.WRITTEN_BOOK_CONTENT), "no book in the screen");
				menu.clickMenuButton(player, LecternMenu.BUTTON_NEXT_PAGE);
				helper.assertValueEqual(menu.getPage(), 1, "page");
				helper.assertTrue(reloaded(helper).getUpdateTag(helper.getLevel().registryAccess()) != null, "saves");
			})
			// The pulse of the turned page flips a copper bulb, which stays that way.
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 5).getValue(CopperBulbBlock.LIT), "no pulse"))
			.thenExecute(() -> {
				player.containerMenu.clickMenuButton(player, LecternMenu.BUTTON_TAKE_BOOK);
				helper.assertFalse(at(helper, 4).getValue(LecternBlock.HAS_BOOK), "still has the book");
				helper.assertValueEqual(count(helper, player, Items.WRITTEN_BOOK), 1, "book back");
				helper.assertFalse(player.containerMenu.stillValid(player), "screen of an empty lectern");
				player.closeContainer();
			})
			.thenWaitUntil(() -> helper.assertFalse(at(helper, 2).getValue(RedstoneLampBlock.LIT), "comparator still sees a book"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aBrokenLittleLecternDropsItsBookOnce(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		place(helper, player, tiny(Items.LECTERN, 1), 4);
		click(helper, player, book(), 4);
		helper.assertValueEqual(reloaded(helper).keepsakes().shown(PixelGrid.index(4, 0, 8)).getCount(), 1, "book after saving");
		dig(helper, player, ItemStack.EMPTY, 4);
		helper.assertValueEqual(count(helper, player, Items.WRITTEN_BOOK), 1, "book");
		helper.assertValueEqual(count(helper, player, Items.LECTERN), 1, "lectern");
		PixelActions.undo(player);
		helper.assertValueEqual(count(helper, player, Items.WRITTEN_BOOK), 1, "undo made another book");
		helper.assertTrue(at(helper, 4).is(Blocks.LECTERN), "undo brings the lectern back");
		helper.succeed();
	}

	// Hives

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleHiveKeepsItsHoney(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		ItemStack full = with(Items.BEEHIVE, DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(BeehiveBlock.HONEY_LEVEL, 5));
		place(helper, player, full.copy(), 4);
		helper.assertTrue(at(helper, 4).is(Blocks.BEEHIVE) && at(helper, 4).getValue(BeehiveBlock.HONEY_LEVEL) == 5, "no full hive: " + at(helper, 4));
		click(helper, player, tiny(Items.GLASS_BOTTLE, 1), 4);
		helper.assertTrue(TinyItem.grow(player.getMainHandItem()).is(Items.HONEY_BOTTLE), "no honey: " + player.getMainHandItem());
		helper.assertValueEqual(at(helper, 4).getValue(BeehiveBlock.HONEY_LEVEL), 0, "honey left");
		player.getInventory().clearContent();
		dig(helper, player, ItemStack.EMPTY, 4);
		helper.assertTrue(ItemStack.isSameItemSameComponents(all(helper, player, Items.BEEHIVE).getFirst(), tiny(Items.BEEHIVE, 1)), "not an empty hive: " + all(helper, player, Items.BEEHIVE).getFirst().getComponentsPatch());

		place(helper, player, tiny(Items.BEE_NEST, 1), 6);
		helper.assertTrue(at(helper, 6).is(Blocks.BEE_NEST), "no nest");
		dig(helper, player, ItemStack.EMPTY, 6);
		helper.assertValueEqual(count(helper, player, Items.BEE_NEST), 1, "nest back");

		// A normal hive with bees in it is too big to put down.
		ItemStack lived = new ItemStack(Items.BEEHIVE);
		lived.set(DataComponents.BEES, new Bees(List.of(BeehiveBlockEntity.Occupant.create(0))));
		place(helper, player, lived, 9);
		helper.assertTrue(at(helper, 9).isAir(), "a big hive went down");
		helper.succeed();
	}

	// Shelves

	private static BlockState shelf(Direction facing) {
		return Blocks.SPRUCE_SHELF.defaultBlockState().setValue(ShelfBlock.FACING, facing);
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleShelfShowsThreeTinyThings(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		place(helper, player, tiny(Items.SPRUCE_SHELF, 1), 4);
		helper.assertTrue(at(helper, 4).is(Blocks.SPRUCE_SHELF), "no shelf: " + at(helper, 4));
		Direction facing = at(helper, 4).getValue(ShelfBlock.FACING);
		helper.assertTrue(facing == player.getDirection().getOpposite(), "shelf faces " + facing);
		set(helper, 4, 0, 8, shelf(Direction.NORTH));

		// The left one, as seen from the front, is the first.
		clickFront(helper, player, tiny(Items.APPLE, 5), 4, 0.9, 0.5);
		helper.assertTrue(player.getMainHandItem().isEmpty(), "still holding " + player.getMainHandItem());
		clickFront(helper, player, tiny(Items.DIAMOND_SWORD, 1), 4, 0.1, 0.5);
		helper.assertValueEqual(inside(helper, 4).getItem(0).getCount(), 5, "apples on the left");
		helper.assertTrue(TinyItem.grow(inside(helper, 4).getItem(2)).is(Items.DIAMOND_SWORD), "no sword on the right");
		// What was there comes into the hand.
		clickFront(helper, player, tiny(Items.STICK, 2), 4, 0.1, 0.5);
		helper.assertTrue(TinyItem.grow(player.getMainHandItem()).is(Items.DIAMOND_SWORD), "no sword in hand but " + player.getMainHandItem());
		// Normal things are far too big for it.
		clickFront(helper, player, new ItemStack(Items.GOLD_INGOT), 4, 0.5, 0.5);
		helper.assertTrue(inside(helper, 4).getItem(1).isEmpty(), "a normal thing on a little shelf");

		LittleContainer fresh = reloaded(helper).container(PixelGrid.index(4, 0, 8));
		helper.assertTrue(fresh.getItem(0).getCount() == 5 && fresh.getItem(2).getCount() == 2, "things after saving");
		PixelBlockEntity seen = new PixelBlockEntity(helper.absolutePos(BLOCK), pixels(helper).getBlockState());
		seen.loadWithComponents(Saving.reader(helper.getLevel().registryAccess(), pixels(helper).getUpdateTag(helper.getLevel().registryAccess())));
		helper.assertValueEqual(seen.container(PixelGrid.index(4, 0, 8)).getItem(0).getCount(), 5, "apples that players see");

		player.getInventory().clearContent();
		dig(helper, player, ItemStack.EMPTY, 4);
		helper.assertValueEqual(count(helper, player, Items.SPRUCE_SHELF), 1, "the shelf");
		helper.assertValueEqual(count(helper, player, Items.APPLE), 5, "apples");
		helper.assertValueEqual(count(helper, player, Items.STICK), 2, "sticks");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleShelvesWithPowerSwapTheHotbar(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		for (int x = 4; x < 7; x++) {
			set(helper, x, 0, 8, shelf(Direction.NORTH));
			set(helper, x, 0, 9, Blocks.REDSTONE_BLOCK.defaultBlockState());
		}
		// Left is where x is high, seen from the front.
		inside(helper, 6).setItem(0, tiny(Items.APPLE, 1));
		inside(helper, 4).setItem(2, tiny(Items.BREAD, 1));
		helper.startSequence()
			.thenWaitUntil(() -> {
				for (int x = 4; x < 7; x++) {
					helper.assertTrue(at(helper, x).getValue(ShelfBlock.POWERED), "no power at " + x);
				}
				helper.assertTrue(at(helper, 6).getValue(ShelfBlock.SIDE_CHAIN_PART) == SideChainPart.LEFT, "left end: " + at(helper, 6));
				helper.assertTrue(at(helper, 5).getValue(ShelfBlock.SIDE_CHAIN_PART) == SideChainPart.CENTER, "middle: " + at(helper, 5));
				helper.assertTrue(at(helper, 4).getValue(ShelfBlock.SIDE_CHAIN_PART) == SideChainPart.RIGHT, "right end: " + at(helper, 4));
			})
			.thenExecute(() -> {
				player.getInventory().clearContent();
				player.getInventory().setItem(1, tiny(Items.DIAMOND, 3));
				player.getInventory().setItem(4, new ItemStack(Items.GOLD_INGOT));
				clickFront(helper, player, ItemStack.EMPTY, 5, 0.5, 0.5);
				helper.assertTrue(TinyItem.grow(player.getInventory().getItem(0)).is(Items.APPLE), "no apple first but " + player.getInventory().getItem(0));
				helper.assertTrue(TinyItem.grow(player.getInventory().getItem(8)).is(Items.BREAD), "no bread last");
				helper.assertTrue(player.getInventory().getItem(1).isEmpty(), "diamonds still carried");
				helper.assertValueEqual(inside(helper, 6).getItem(1).getCount(), 3, "diamonds on the shelf");
				helper.assertTrue(player.getInventory().getItem(4).is(Items.GOLD_INGOT), "the normal thing went");
				set(helper, 5, 0, 9, Blocks.AIR.defaultBlockState());
			})
			.thenWaitUntil(() -> {
				helper.assertFalse(at(helper, 5).getValue(ShelfBlock.POWERED), "still has power");
				for (int x = 4; x < 7; x++) {
					helper.assertTrue(at(helper, x).getValue(ShelfBlock.SIDE_CHAIN_PART) == SideChainPart.UNCONNECTED, "still joined: " + at(helper, x));
				}
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aComparatorBehindALittleShelfReadsIt(GameTestHelper helper) {
		floor(helper);
		// One behind it and one in front of it. Only the one behind reads anything.
		for (int x : new int[] {4, 8}) {
			set(helper, x, 0, 8, shelf(x == 4 ? Direction.NORTH : Direction.SOUTH));
			set(helper, x, 0, 9, Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.NORTH));
			set(helper, x, 0, 10, Blocks.REDSTONE_WIRE.defaultBlockState());
			inside(helper, x).setItem(0, tiny(Items.APPLE, 64));
			inside(helper, x).setItem(2, tiny(Items.STICK, 1));
		}
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertValueEqual(at(helper, 4, 0, 10).getValue(RedstoneWireBlock.POWER), 5, "power from the first and the last"))
			.thenIdle(10)
			.thenExecute(() -> {
				helper.assertValueEqual(at(helper, 8, 0, 10).getValue(RedstoneWireBlock.POWER), 0, "power from the front");
				inside(helper, 4).setItem(1, tiny(Items.STICK, 1));
			})
			.thenWaitUntil(() -> helper.assertValueEqual(at(helper, 4, 0, 10).getValue(RedstoneWireBlock.POWER), 7, "power from all three"))
			.thenSucceed();
	}

	// Copper golem statues

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleStatueKeepsItsPose(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		Item statue = Blocks.COPPER_GOLEM_STATUE.weathering().exposed().asItem();
		ItemStack named = tiny(statue, 1);
		named.set(DataComponents.CUSTOM_NAME, Component.literal("Rusty"));
		named.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(CopperGolemStatueBlock.POSE, CopperGolemStatueBlock.Pose.SITTING));
		place(helper, player, named, 4);
		helper.assertTrue(at(helper, 4).getBlock() instanceof CopperGolemStatueBlock, "no statue: " + at(helper, 4));
		helper.assertTrue(at(helper, 4).getValue(CopperGolemStatueBlock.POSE) == CopperGolemStatueBlock.Pose.SITTING, "not sitting: " + at(helper, 4));
		set(helper, 4, 0, 9, Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.NORTH));
		set(helper, 4, 0, 10, Blocks.REDSTONE_WIRE.defaultBlockState());

		click(helper, player, tiny(Items.STICK, 1), 4);
		helper.assertTrue(at(helper, 4).getValue(CopperGolemStatueBlock.POSE) == CopperGolemStatueBlock.Pose.RUNNING, "does not run: " + at(helper, 4));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertValueEqual(at(helper, 4, 0, 10).getValue(RedstoneWireBlock.POWER), 3, "power"))
			.thenExecute(() -> {
				// Waxed and scraped it is still the same one.
				click(helper, player, tiny(Items.HONEYCOMB, 1), 4);
				helper.assertTrue(at(helper, 4).is(Blocks.COPPER_GOLEM_STATUE.waxed().exposed()), "not waxed: " + at(helper, 4));
				click(helper, player, tiny(Items.IRON_AXE, 1), 4);
				click(helper, player, tiny(Items.IRON_AXE, 1), 4);
				Block clean = Blocks.COPPER_GOLEM_STATUE.weathering().unaffected();
				helper.assertTrue(at(helper, 4).is(clean), "not scraped: " + at(helper, 4));
				helper.assertTrue(at(helper, 4).getValue(CopperGolemStatueBlock.POSE) == CopperGolemStatueBlock.Pose.RUNNING, "stands differently: " + at(helper, 4));
				helper.assertValueEqual(count(helper, player, statue), 0, "statues that fell off");

				player.getInventory().clearContent();
				dig(helper, player, tiny(Items.IRON_PICKAXE, 1), 4);
				helper.assertValueEqual(count(helper, player, clean.asItem()), 1, "the statue");
				ItemStack dug = all(helper, player, clean.asItem()).getFirst();
				helper.assertTrue(dug.has(DataComponents.CUSTOM_NAME), "name lost");
				helper.assertTrue(dug.get(DataComponents.BLOCK_STATE).get(CopperGolemStatueBlock.POSE) == CopperGolemStatueBlock.Pose.RUNNING, "pose lost");
			})
			.thenSucceed();
	}

	// Broken from outside

	/** A banner, a full pot and a lectern with a book, and what has to be left of them: each thing once. */
	private static ServerPlayer collection(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		place(helper, player, banner(helper), 4);
		place(helper, player, tiny(Items.DECORATED_POT, 1), 6);
		click(helper, player, tiny(Items.DIAMOND, 1), 6);
		place(helper, player, tiny(Items.LECTERN, 1), 8);
		click(helper, player, book(), 8);
		player.getInventory().clearContent();
		return player;
	}

	private static void assertAllOnce(GameTestHelper helper, ServerPlayer player) {
		helper.assertValueEqual(count(helper, player, Items.BANNER.pick(DyeColor.RED)), 1, "banner");
		helper.assertTrue(all(helper, player, Items.BANNER.pick(DyeColor.RED)).getFirst().has(DataComponents.BANNER_PATTERNS), "patterns lost");
		helper.assertValueEqual(count(helper, player, Items.DECORATED_POT), 1, "pot");
		helper.assertValueEqual(count(helper, player, Items.DIAMOND), 1, "diamond");
		helper.assertValueEqual(count(helper, player, Items.WRITTEN_BOOK), 1, "book");
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aBigPlayerBreakingTheBlockGetsEachLittleThingOnce(GameTestHelper helper) {
		ServerPlayer player = collection(helper);
		ServerPlayer big = Testing.survivor(helper, Testing.pixel(BLOCK, 4.5, 0, -8.0), Items.AIR);
		big.gameMode.destroyBlock(helper.absolutePos(BLOCK));
		assertAllOnce(helper, player);
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aBlockThatVanishesLeavesEachLittleThingOnce(GameTestHelper helper) {
		ServerPlayer player = collection(helper);
		helper.setBlock(BLOCK, Blocks.AIR);
		assertAllOnce(helper, player);
		helper.succeed();
	}
}
