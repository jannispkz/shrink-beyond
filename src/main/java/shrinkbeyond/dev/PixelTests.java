package shrinkbeyond.dev;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** Run these in a development world with "/test runall". They are not part of the finished mod. */
@GameTestHolder(ShrinkBeyond.ID)
public class PixelTests {
	private static final String EMPTY = "shrinkbeyond:empty";
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);

	private static ServerPlayer survivor(GameTestHelper helper, Item tool) {
		return Testing.survivor(helper, Vec3.atBottomCenterOf(BLOCK.above()), tool);
	}

	/** A tiny player standing in the middle on top of the block. */
	private static ServerPlayer tiny(GameTestHelper helper, Item tool) {
		ServerPlayer player = survivor(helper, tool);
		TinySize.setScale(player, TinySize.TINY_SCALE);
		player.refreshDimensions();
		return player;
	}

	private static PixelRegion region(GameTestHelper helper, int x, int y, int z, int size) {
		return new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(x, y, z), size);
	}

	private static BlockHitResult top(GameTestHelper helper, int x, int y, int z) {
		BlockPos pos = helper.absolutePos(BLOCK);
		return new BlockHitResult(Vec3.atLowerCornerOf(pos).add((x + 0.5) / 16, (y + 1) / 16.0, (z + 0.5) / 16), Direction.UP, pos, false);
	}

	private static void rightClick(ServerPlayer player, BlockHitResult hit) {
		player.gameMode.useItemOn(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
	}

	private static int tinyCount(ServerPlayer player, Item item) {
		ItemStack wanted = TinyItem.shrink(new ItemStack(item));
		return player.getInventory().items.stream().filter(stack -> ItemStack.isSameItemSameComponents(stack, wanted)).mapToInt(ItemStack::getCount).sum();
	}

	private static PixelGrid grid(GameTestHelper helper) {
		return Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK));
	}

	@GameTest(template = EMPTY)
	public static void digAndPutBack(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.STONE);
		ServerPlayer player = tiny(helper, Items.IRON_PICKAXE);
		PixelActions.dig(player, region(helper, 4, 15, 4, 1));
		helper.assertTrue(helper.getBlockState(BLOCK).getBlock() instanceof PixelBlock, "stone should have turned into pixels");
		helper.assertValueEqual(grid(helper).count(), 4095, "pixels left");
		helper.assertValueEqual(tinyCount(player, Items.COBBLESTONE), 1, "tiny cobblestone");

		player.setItemInHand(InteractionHand.MAIN_HAND, TinyItem.shrink(new ItemStack(Items.STONE, 3)));
		rightClick(player, top(helper, 4, 14, 4));
		helper.assertBlockPresent(Blocks.STONE, BLOCK);
		helper.assertValueEqual(tinyCount(player, Items.STONE), 2, "tiny stone after putting it back");
		helper.succeed();
	}

	/** The grey specks of dirt are real stone, on the outside where the texture has them and inside as well. */
	@GameTest(template = EMPTY)
	public static void dirtHasStonesInIt(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.DIRT);
		PixelGrid grid = grid(helper);
		// The dirt texture has stones at 6,1 and 1,3, which seen from the north are this far from the left and the top.
		helper.assertTrue(grid.get(15 - 6, 14, 0).is(Blocks.STONE), "the stone at 6,1 on the north side");
		helper.assertTrue(grid.get(15 - 1, 12, 0).is(Blocks.STONE), "the stone at 1,3 on the north side");
		helper.assertTrue(grid.get(6, 14, 15).is(Blocks.STONE), "the same stone on the south side");
		helper.assertTrue(grid.get(15 - 2, 14, 0).is(Blocks.DIRT), "plain dirt next to it");

		int inside = 0;
		for (int y = 1; y < 15; y++) {
			for (int z = 1; z < 15; z++) {
				for (int x = 1; x < 15; x++) {
					inside += grid.get(x, y, z).is(Blocks.STONE) ? 1 : 0;
				}
			}
		}
		helper.assertTrue(inside > 40 && inside < 200, "stones inside the block: " + inside);
		helper.assertValueEqual(grid.count(), 4096, "pixels");

		// All of it together is still just a block of dirt.
		Pixels.write(helper.getLevel(), helper.absolutePos(BLOCK), grid);
		helper.assertBlockPresent(Blocks.DIRT, BLOCK);

		// The grass on top is not dirt, so it has no stones.
		helper.setBlock(BLOCK, Blocks.GRASS_BLOCK);
		PixelGrid grass = grid(helper);
		for (int i = PixelGrid.index(0, 15, 0); i < PixelGrid.VOLUME; i++) {
			helper.assertTrue(grass.get(i).is(Blocks.GRASS_BLOCK), "grass on top");
		}
		Pixels.write(helper.getLevel(), helper.absolutePos(BLOCK), grass);
		helper.assertBlockPresent(Blocks.GRASS_BLOCK, BLOCK);
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void stonesInDirtNeedAPickaxe(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.DIRT);
		ServerPlayer player = tiny(helper, Items.IRON_SHOVEL);
		player.getAttribute(Attributes.BLOCK_INTERACTION_RANGE).setBaseValue(100.0);
		// A stone on the north side, and the dirt next to it.
		PixelActions.dig(player, region(helper, 15 - 6, 14, 0, 1));
		helper.assertValueEqual(tinyCount(player, Items.COBBLESTONE), 0, "cobblestone dug with a shovel");
		PixelActions.dig(player, region(helper, 15 - 2, 14, 0, 1));
		helper.assertValueEqual(tinyCount(player, Items.DIRT), 1, "dirt");

		player.setItemInHand(InteractionHand.MAIN_HAND, TinyItem.shrink(new ItemStack(Items.IRON_PICKAXE)));
		PixelActions.dig(player, region(helper, 15 - 1, 12, 0, 1));
		helper.assertValueEqual(tinyCount(player, Items.COBBLESTONE), 1, "cobblestone dug with a pickaxe");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void wholeBlockFillsTheInventory(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.STONE);
		ServerPlayer player = tiny(helper, Items.DIAMOND_PICKAXE);
		for (int y = 8; y >= 0; y -= 8) {
			for (int corner = 0; corner < 4; corner++) {
				player.setPos(Vec3.atLowerCornerOf(helper.absolutePos(BLOCK)).add((corner & 1) * 0.5 + 0.25, (y + 8) / 16.0, (corner >> 1) * 0.5 + 0.25));
				PixelActions.dig(player, region(helper, (corner & 1) * 8, y, (corner >> 1) * 8, 8));
			}
		}
		helper.assertBlockPresent(Blocks.AIR, BLOCK);
		helper.assertTrue(tinyCount(player, Items.COBBLESTONE) >= 35 * 64, "the inventory should be full of cobblestone");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void heldBlockUnpacks(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.STONE);
		ServerPlayer player = tiny(helper, Items.OAK_PLANKS);
		rightClick(player, top(helper, 5, 15, 5));
		helper.assertValueEqual(player.getInventory().countItem(Items.OAK_PLANKS), 0, "normal planks");
		helper.assertValueEqual(tinyCount(player, Items.OAK_PLANKS), 63, "tiny planks");
		PixelGrid above = Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK.above()));
		helper.assertTrue(above.get(5, 0, 5).is(Blocks.OAK_PLANKS), "the pixel should be there");
		helper.assertValueEqual(above.count(), 1, "pixels placed");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void cannotBuildInsideYourself(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.STONE);
		ServerPlayer player = tiny(helper, Items.OAK_PLANKS);
		helper.getLevel().addFreshEntity(player);
		rightClick(player, top(helper, 8, 15, 8));
		int placed = Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK.above())).count();
		player.discard();
		helper.assertValueEqual(placed, 0, "pixels placed");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void undoReturnsEverything(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.STONE);
		ServerPlayer player = tiny(helper, Items.IRON_PICKAXE);
		PixelActions.dig(player, region(helper, 4, 12, 4, 4));
		helper.assertValueEqual(tinyCount(player, Items.COBBLESTONE), 64, "pixels after digging");
		player.getInventory().selected = player.getInventory().findSlotMatchingItem(TinyItem.shrink(new ItemStack(Items.COBBLESTONE)));
		rightClick(player, top(helper, 5, 11, 5));
		helper.assertValueEqual(tinyCount(player, Items.COBBLESTONE), 63, "pixels after placing");
		PixelActions.undo(player);
		helper.assertValueEqual(tinyCount(player, Items.COBBLESTONE), 64, "pixels after undoing the placing");
		PixelActions.undo(player);
		helper.assertValueEqual(tinyCount(player, Items.COBBLESTONE), 0, "pixels after undoing the digging");
		helper.assertBlockPresent(Blocks.STONE, BLOCK);
		PixelActions.undo(player);
		helper.assertBlockPresent(Blocks.STONE, BLOCK);
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void wrongToolGivesNothing(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.DIAMOND_ORE);
		ServerPlayer player = tiny(helper, Items.WOODEN_PICKAXE);
		PixelActions.dig(player, region(helper, 4, 15, 4, 1));
		helper.assertValueEqual(tinyCount(player, Items.DIAMOND), 0, "diamonds");
		player.setItemInHand(InteractionHand.MAIN_HAND, TinyItem.shrink(new ItemStack(Items.IRON_PICKAXE)));
		PixelActions.dig(player, region(helper, 5, 15, 4, 1));
		helper.assertValueEqual(tinyCount(player, Items.DIAMOND), 1, "diamonds with a tiny iron pickaxe");
		helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 1, "wear of the tiny pickaxe");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void refusesCheating(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.STONE);
		ServerPlayer player = tiny(helper, Items.IRON_PICKAXE);
		PixelActions.dig(player, region(helper, 0, 0, 0, 1));
		PixelActions.dig(player, region(helper, 8, 8, 8, 8));
		PixelActions.dig(player, region(helper, 5, 12, 5, 4));
		PixelActions.dig(player, region(helper, 15, 15, 15, 3));
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), 99999, 1));
		TinySize.setScale(player, 1.0);
		PixelActions.dig(player, region(helper, 4, 15, 4, 1));
		helper.assertBlockPresent(Blocks.STONE, BLOCK);

		TinySize.setScale(player, TinySize.TINY_SCALE);
		for (Block block : new Block[] {Blocks.CHEST, Blocks.BEDROCK, Blocks.OAK_DOOR}) {
			helper.setBlock(BLOCK, block);
			PixelActions.dig(player, region(helper, 8, 12, 8, 1));
			helper.assertBlockPresent(block, BLOCK);
		}
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void cannotDigFasterThanPossible(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.OBSIDIAN);
		ServerPlayer player = tiny(helper, Items.DIAMOND_PICKAXE);
		for (int x = 0; x < 16; x++) {
			PixelActions.dig(player, region(helper, x, 15, 8, 1));
		}
		int dug = 4096 - grid(helper).count();
		helper.assertTrue(dug > 0 && dug < 12, "dug " + dug + " pixels of obsidian at once");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void wholeBlocksAreTooBig(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.CHEST);
		ServerPlayer player = tiny(helper, Items.CRAFTING_TABLE);
		player.gameMode.destroyBlock(helper.absolutePos(BLOCK));
		helper.assertBlockPresent(Blocks.CHEST, BLOCK);

		helper.setBlock(BLOCK, Blocks.STONE);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.CHEST));
		rightClick(player, top(helper, 2, 15, 2));
		helper.assertBlockPresent(Blocks.AIR, BLOCK.above());
		helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "chests in hand");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void bigPlayersCollectTheRest(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.STONE);
		PixelActions.dig(tiny(helper, Items.IRON_PICKAXE), region(helper, 4, 15, 4, 1));
		ServerPlayer big = survivor(helper, Items.IRON_PICKAXE);
		big.gameMode.destroyBlock(helper.absolutePos(BLOCK));
		helper.assertBlockPresent(Blocks.AIR, BLOCK);
		helper.assertItemEntityCountIs(Items.COBBLESTONE, BLOCK, 2.0, 1);
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void growingNeedsRoom(GameTestHelper helper) {
		for (BlockPos pos : BlockPos.betweenClosed(1, 1, 1, 3, 4, 3)) {
			helper.setBlock(pos, Blocks.STONE);
		}
		helper.setBlock(2, 3, 2, Blocks.AIR);
		ServerPlayer player = tiny(helper, Items.AIR);
		helper.assertTrue(TinySize.findRoomToGrow(player, 1.0).isEmpty(), "one block of air is not enough");

		helper.setBlock(2, 4, 2, Blocks.AIR);
		player.setPos(Vec3.atLowerCornerOf(helper.absolutePos(BLOCK.above())).add(0.05, 0.0, 0.05));
		Vec3 spot = TinySize.findRoomToGrow(player, 1.0).orElse(null);
		helper.assertTrue(spot != null, "two blocks of air are enough");
		TinySize.setScale(player, 1.0);
		player.refreshDimensions();
		player.setPos(spot);
		helper.assertTrue(helper.getLevel().noCollision(player), "a grown player should not be stuck in a wall");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void stairsKeepTheirShape(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.OAK_STAIRS);
		AABB before = helper.getBlockState(BLOCK).getShape(helper.getLevel(), helper.absolutePos(BLOCK)).bounds();
		helper.assertValueEqual(grid(helper).count(), 3072, "pixels in stairs");
		helper.assertValueEqual(grid(helper).shape().bounds(), before, "bounds");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void flowersAndLeavesSurvive(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.GRASS_BLOCK);
		helper.setBlock(BLOCK.above(), Blocks.POPPY);
		ServerPlayer player = tiny(helper, Items.IRON_SHOVEL);
		PixelActions.dig(player, region(helper, 4, 15, 4, 1));
		helper.assertTrue(helper.getBlockState(BLOCK).getBlock() instanceof PixelBlock, "grass should have turned into pixels");
		helper.assertBlockPresent(Blocks.POPPY, BLOCK.above());

		helper.setBlock(BLOCK.above(), Blocks.AIR);
		helper.setBlock(BLOCK, Blocks.OAK_LOG);
		helper.setBlock(BLOCK.east(), Blocks.OAK_LEAVES);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
		PixelActions.dig(player, region(helper, 4, 15, 4, 1));
		helper.runAfterDelay(5, () -> {
			helper.assertValueEqual(helper.getBlockState(BLOCK.east()).getValue(LeavesBlock.DISTANCE), 1, "distance of the leaves to the log");
			helper.succeed();
		});
	}

	@GameTest(template = EMPTY)
	public static void pixelsSaveAndLoad(GameTestHelper helper) {
		BlockState log = Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
		helper.setBlock(BLOCK, log);
		ServerPlayer player = tiny(helper, Items.IRON_AXE);
		PixelActions.dig(player, region(helper, 4, 15, 4, 1));
		BlockPos pos = helper.absolutePos(BLOCK);
		BlockEntity before = helper.getLevel().getBlockEntity(pos);
		var registries = helper.getLevel().registryAccess();
		BlockEntity after = BlockEntity.loadStatic(pos, before.getBlockState(), before.saveWithFullMetadata(registries), registries);
		PixelGrid loaded = ((PixelBlockEntity) after).grid();
		helper.assertValueEqual(loaded.count(), 4095, "pixels after loading");
		helper.assertTrue(loaded.get(0) == log, "the log should still be turned");

		player.setItemInHand(InteractionHand.MAIN_HAND, TinyItem.shrink(new ItemStack(Items.OAK_LOG)));
		rightClick(player, top(helper, 4, 14, 4));
		helper.assertTrue(helper.getBlockState(BLOCK) == log, "putting the pixel back should give the same turned log");
		helper.succeed();
	}

	/** Clicks a side of one pixel above the block. */
	private static void clickAbove(GameTestHelper helper, ServerPlayer player, int x, int y, int z, Direction face) {
		BlockPos pos = helper.absolutePos(BLOCK.above());
		Vec3 middle = new Vec3(x + 0.5, y + 0.5, z + 0.5).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5));
		rightClick(player, new BlockHitResult(Vec3.atLowerCornerOf(pos).add(middle.scale(1.0 / 16)), face, pos, false));
	}

	private static void hold(ServerPlayer player, Item item, int count) {
		player.setItemInHand(InteractionHand.MAIN_HAND, TinyItem.shrink(new ItemStack(item, count)));
	}

	private static BlockState above(GameTestHelper helper, int x, int y, int z) {
		return Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK.above())).get(x, y, z);
	}

	@GameTest(template = EMPTY)
	public static void littleDoorsWork(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.STONE);
		ServerPlayer player = tiny(helper, Items.AIR);
		hold(player, Items.OAK_DOOR, 1);
		rightClick(player, top(helper, 4, 15, 4));
		helper.assertTrue(above(helper, 4, 0, 4).is(Blocks.OAK_DOOR) && above(helper, 4, 1, 4).is(Blocks.OAK_DOOR), "a door is two pixels high");
		helper.assertTrue(player.getMainHandItem().isEmpty(), "one door is enough for that");

		clickAbove(helper, player, 4, 1, 4, Direction.SOUTH);
		for (int y = 0; y < 2; y++) {
			helper.assertTrue(above(helper, 4, y, 4).getValue(DoorBlock.OPEN), "both halves should be open");
		}
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK.above()), PixelGrid.index(4, 1, 4), 1));
		helper.assertBlockPresent(Blocks.AIR, BLOCK.above());
		helper.assertValueEqual(tinyCount(player, Items.OAK_DOOR), 1, "doors after taking it down");
		PixelActions.undo(player);
		helper.assertTrue(above(helper, 4, 0, 4).is(Blocks.OAK_DOOR) && above(helper, 4, 1, 4).is(Blocks.OAK_DOOR), "undoing brings both halves back");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void littleBlocksFollowTheRules(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.STONE);
		ServerPlayer player = tiny(helper, Items.AIR);
		hold(player, Items.OAK_PLANKS, 1);
		rightClick(player, top(helper, 4, 15, 4));
		hold(player, Items.TORCH, 2);
		clickAbove(helper, player, 4, 0, 4, Direction.SOUTH);
		helper.assertTrue(above(helper, 4, 0, 5).is(Blocks.WALL_TORCH), "torches hang on walls");
		helper.assertTrue(helper.getLevel().getBlockState(helper.absolutePos(BLOCK.above())).getLightEmission() > 8, "torches should be bright");
		clickAbove(helper, player, 4, 0, 5, Direction.SOUTH);
		helper.assertTrue(above(helper, 4, 0, 6).isAir(), "torches do not hang on torches");
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK.above()), PixelGrid.index(4, 0, 4), 1));
		helper.assertBlockPresent(Blocks.AIR, BLOCK.above());
		helper.assertValueEqual(tinyCount(player, Items.TORCH), 2, "torches after their wall is gone");

		hold(player, Items.OAK_FENCE, 2);
		rightClick(player, top(helper, 4, 15, 4));
		rightClick(player, top(helper, 5, 15, 4));
		helper.assertTrue(above(helper, 4, 0, 4).getValue(FenceBlock.EAST) && above(helper, 5, 0, 4).getValue(FenceBlock.WEST), "fences should connect");

		hold(player, Items.OAK_SLAB, 2);
		rightClick(player, top(helper, 4, 15, 8));
		helper.assertTrue(above(helper, 4, 0, 8).getValue(SlabBlock.TYPE) == SlabType.BOTTOM, "a slab on the floor");
		BlockPos pos = helper.absolutePos(BLOCK.above());
		rightClick(player, new BlockHitResult(Vec3.atLowerCornerOf(pos).add(4.5 / 16, 0.5 / 16, 8.5 / 16), Direction.UP, pos, false));
		helper.assertTrue(above(helper, 4, 0, 8).getValue(SlabBlock.TYPE) == SlabType.DOUBLE, "a slab on a slab");

		PixelGrid grid = Pixels.read(helper.getLevel(), pos);
		var registries = helper.getLevel().registryAccess();
		PixelGrid loaded = PixelGrid.load(grid.save(), registries.lookupOrThrow(Registries.BLOCK));
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			helper.assertTrue(loaded.pixel(i) == grid.pixel(i), "everything should be the same after saving");
		}
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void tinyThingsMakeTinyThings(GameTestHelper helper) {
		ServerPlayer player = tiny(helper, Items.AIR);
		var grid = player.inventoryMenu;
		grid.getSlot(1).set(TinyItem.shrink(new ItemStack(Items.OAK_LOG, 2)));
		ItemStack planks = grid.getSlot(0).getItem();
		helper.assertTrue(ItemStack.matches(planks, TinyItem.shrink(new ItemStack(Items.OAK_PLANKS, 4))), "tiny logs should give tiny planks, not " + planks);
		grid.getSlot(2).set(new ItemStack(Items.OAK_LOG));
		helper.assertTrue(grid.getSlot(0).getItem().isEmpty(), "two logs make nothing");
		grid.getSlot(1).set(ItemStack.EMPTY);
		helper.assertTrue(ItemStack.matches(grid.getSlot(0).getItem(), new ItemStack(Items.OAK_PLANKS, 4)), "normal logs should still give normal planks");

		for (int slot = 1; slot <= 4; slot++) {
			grid.getSlot(slot).set(new ItemStack(Items.OAK_PLANKS));
		}
		grid.getSlot(3).set(TinyItem.shrink(new ItemStack(Items.OAK_PLANKS)));
		helper.assertTrue(TinyItem.isTiny(grid.getSlot(0).getItem()), "a crafting table with a tiny part is tiny");
		for (int slot = 1; slot <= 4; slot++) {
			grid.getSlot(slot).set(ItemStack.EMPTY);
		}
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void tinyItemsComeBackTheSame(GameTestHelper helper) {
		for (Item item : new Item[] {Items.DIAMOND_PICKAXE, Items.OAK_PLANKS, Items.APPLE, Items.IRON_CHESTPLATE, Items.DRAGON_EGG}) {
			ItemStack normal = new ItemStack(item);
			ItemStack tiny = TinyItem.shrink(normal);
			helper.assertTrue(!ItemStack.isSameItem(tiny, normal), item + " should turn into something else");
			helper.assertTrue(ItemStack.matches(TinyItem.grow(tiny), normal), item + " should be the same after growing");
			var registries = helper.getLevel().registryAccess();
			helper.assertTrue(ItemStack.matches(ItemStack.parse(registries, tiny.save(registries)).orElseThrow(), tiny), item + " should be the same after saving");
		}
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void aimingIsExact(GameTestHelper helper) {
		RandomSource random = RandomSource.create(1);
		PixelGrid.Editor editor = PixelGrid.EMPTY.edit();
		for (int i = 0; i < 60; i++) {
			editor.set(random.nextInt(PixelGrid.VOLUME), Blocks.STONE.defaultBlockState());
		}
		PixelGrid grid = editor.build();
		for (int i = 0; i < 5000; i++) {
			Vec3 from = new Vec3(random.nextDouble() * 3 - 1, random.nextDouble() * 3 - 1, random.nextDouble() * 3 - 1);
			Vec3 to = new Vec3(random.nextDouble() * 3 - 1, random.nextDouble() * 3 - 1, random.nextDouble() * 3 - 1);
			BlockHitResult slow = AABB.clip(grid.shape().toAabbs(), from, to, BlockPos.ZERO);
			BlockHitResult fast = grid.shape().clip(from, to, BlockPos.ZERO);
			if (fast != null && fast.isInside()) {
				continue;
			}
			helper.assertTrue((slow == null) == (fast == null), "ray " + i + " should hit the same");
			if (slow != null) {
				helper.assertTrue(slow.getLocation().distanceTo(fast.getLocation()) < 1.0E-5, "ray " + i + " should hit the same place");
			}
		}
		helper.succeed();
	}
}
