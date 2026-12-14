package shrinkbeyond.dev;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtOps;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RedStoneOreBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.Ores;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** Run these in a development world with "/test runall". They are not part of the finished mod. */
@GameTestNamespace(ShrinkBeyond.ID)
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
		return Testing.tinyCount(player, item);
	}

	private static PixelGrid grid(GameTestHelper helper) {
		return Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK));
	}

	@GameTest(structure = EMPTY)
	public static void digAndPutBack(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.STONE);
		ServerPlayer player = tiny(helper, Items.IRON_PICKAXE);
		PixelActions.dig(player, region(helper, 4, 15, 4, 1));
		helper.assertTrue(helper.getBlockState(BLOCK).getBlock() instanceof PixelBlock, "stone should have turned into pixels");
		helper.assertValueEqual(grid(helper).count(), 4095, "pixels left");
		helper.assertValueEqual(tinyCount(player, Items.COBBLESTONE), 1, "tiny cobblestone for a single pixel");

		player.setItemInHand(InteractionHand.MAIN_HAND, TinyItem.shrink(new ItemStack(Items.STONE, 3)));
		rightClick(player, top(helper, 4, 14, 4));
		helper.assertBlockPresent(Blocks.STONE, BLOCK);
		helper.assertValueEqual(tinyCount(player, Items.STONE), 2, "tiny stone after putting it back");
		helper.succeed();
	}

	/** The grey specks of dirt are real stone, on the outside where the texture has them and inside as well. */
	@GameTest(structure = EMPTY)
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

	@GameTest(structure = EMPTY)
	public static void stonesInDirtNeedAPickaxe(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.DIRT);
		PixelGrid grid = grid(helper);
		int stones = 0;
		for (int y = 0; y < 8; y++) {
			for (int z = 0; z < 8; z++) {
				for (int x = 0; x < 8; x++) {
					stones += grid.get(x, y, z).is(Blocks.STONE) ? 1 : 0;
				}
			}
		}
		helper.assertTrue(stones > 0, "stones in that corner");
		ServerPlayer player = tiny(helper, Items.IRON_SHOVEL);
		PixelActions.remove(player, region(helper, 0, 0, 0, 8));
		helper.assertValueEqual(tinyCount(player, Items.COBBLESTONE), 0, "cobblestone dug with a shovel");
		helper.assertValueEqual(tinyCount(player, Items.DIRT), 512 - stones, "dirt");

		helper.setBlock(BLOCK, Blocks.DIRT);
		player = tiny(helper, Items.IRON_PICKAXE);
		PixelActions.remove(player, region(helper, 0, 0, 0, 8));
		helper.assertValueEqual(tinyCount(player, Items.COBBLESTONE), stones, "cobblestone dug with a pickaxe");
		helper.succeed();
	}

	/** Digs out a whole block, the way someone with all the time in the world would. */
	private static void digEverything(ServerPlayer player, GameTestHelper helper) {
		for (int corner = 0; corner < 8; corner++) {
			PixelActions.remove(player, region(helper, (corner & 1) * 8, (corner >> 1 & 1) * 8, (corner >> 2) * 8, 8));
		}
		helper.assertBlockPresent(Blocks.AIR, BLOCK);
	}

	@GameTest(structure = EMPTY)
	public static void wholeBlockFillsTheInventory(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.STONE);
		ServerPlayer player = tiny(helper, Items.DIAMOND_PICKAXE);
		// Quick enough that the server believes eight big pieces at once.
		player.getAttribute(Attributes.BLOCK_BREAK_SPEED).setBaseValue(100.0);
		for (int y = 8; y >= 0; y -= 8) {
			for (int corner = 0; corner < 4; corner++) {
				player.setPos(Vec3.atLowerCornerOf(helper.absolutePos(BLOCK)).add((corner & 1) * 0.5 + 0.25, (y + 8) / 16.0, (corner >> 1) * 0.5 + 0.25));
				PixelActions.dig(player, region(helper, (corner & 1) * 8, y, (corner >> 1) * 8, 8));
			}
		}
		helper.assertBlockPresent(Blocks.AIR, BLOCK);
		helper.assertTrue(tinyCount(player, Items.COBBLESTONE) >= 35 * 64, "the inventory should be full of cobblestone");
		helper.assertValueEqual(total(helper, player, Items.COBBLESTONE), 4096, "one piece for every pixel");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void woodIsPlanksWhateverItLooksLike(GameTestHelper helper) {
		for (var made : new Block[][] {{Blocks.OAK_LOG, Blocks.OAK_PLANKS}, {Blocks.STRIPPED_CHERRY_LOG, Blocks.CHERRY_PLANKS}, {Blocks.CRIMSON_STEM, Blocks.CRIMSON_PLANKS}, {Blocks.BAMBOO_BLOCK, Blocks.BAMBOO_PLANKS}}) {
			helper.setBlock(BLOCK, made[0]);
			ServerPlayer player = tiny(helper, Items.IRON_AXE);
			PixelActions.remove(player, region(helper, 0, 0, 0, 4));
			helper.assertValueEqual(tinyCount(player, made[1].asItem()), 64, "tiny planks from " + made[0]);
			helper.assertValueEqual(tinyCount(player, made[0].asItem()), 0, "tiny logs from " + made[0]);
		}
		// Stairs are a part of the block they are cut from.
		helper.setBlock(BLOCK, Blocks.OAK_STAIRS);
		ServerPlayer player = tiny(helper, Items.IRON_AXE);
		PixelActions.remove(player, region(helper, 0, 0, 0, 4));
		helper.assertValueEqual(tinyCount(player, Items.OAK_PLANKS), 64, "tiny planks from stairs");
		helper.setBlock(BLOCK, Blocks.STONE_BRICK_SLAB);
		player = tiny(helper, Items.IRON_PICKAXE);
		PixelActions.remove(player, region(helper, 0, 0, 0, 4));
		helper.assertValueEqual(tinyCount(player, Items.STONE_BRICKS), 64, "tiny stone bricks from a slab");
		helper.succeed();
	}

	/** Every pixel of something precious is one of what it is made of, and every fleck of ore one of its ore. */
	@GameTest(structure = EMPTY)
	public static void preciousThingsGiveWhatTheyAre(GameTestHelper helper) {
		Object[][] precious = {
			{Blocks.DIAMOND_BLOCK, Items.DIAMOND}, {Blocks.DIAMOND_ORE, Items.DIAMOND}, {Blocks.DEEPSLATE_DIAMOND_ORE, Items.DIAMOND},
			{Blocks.IRON_BLOCK, Items.IRON_INGOT}, {Blocks.IRON_ORE, Items.RAW_IRON}, {Blocks.RAW_IRON_BLOCK, Items.RAW_IRON},
			{Blocks.GOLD_ORE, Items.RAW_GOLD}, {Blocks.COPPER_ORE, Items.RAW_COPPER}, {Blocks.EMERALD_ORE, Items.EMERALD},
			{Blocks.LAPIS_ORE, Items.LAPIS_LAZULI}, {Blocks.REDSTONE_ORE, Items.REDSTONE}, {Blocks.COAL_ORE, Items.COAL},
			{Blocks.NETHER_GOLD_ORE, Items.GOLD_NUGGET}, {Blocks.NETHER_QUARTZ_ORE, Items.QUARTZ}, {Blocks.ANCIENT_DEBRIS, Items.ANCIENT_DEBRIS},
			{Blocks.ANVIL, Items.IRON_INGOT}, {Blocks.HAY_BLOCK, Items.WHEAT}
		};
		for (Object[] entry : precious) {
			Block block = (Block) entry[0];
			helper.setBlock(BLOCK, block);
			PixelGrid grid = grid(helper);
			int expected = 0;
			for (int y = 0; y < 8; y++) {
				for (int z = 0; z < 8; z++) {
					for (int x = 0; x < 8; x++) {
						expected += grid.get(x, y, z).is(block) ? 1 : 0;
					}
				}
			}
			helper.assertTrue(expected > 0, "some " + block + " in the corner");
			ServerPlayer player = tiny(helper, Items.NETHERITE_PICKAXE);
			PixelActions.remove(player, region(helper, 0, 0, 0, 8));
			helper.assertValueEqual(tinyCount(player, (Item) entry[1]), expected, "tiny " + entry[1] + " from " + block);
			if (entry[1] != block.asItem()) {
				helper.assertValueEqual(tinyCount(player, block.asItem()), 0, "tiny blocks of " + block);
			}
		}
		helper.succeed();
	}

	/** It glows when it is touched, and somebody dug into it before that was over. */
	@GameTest(structure = EMPTY)
	public static void glowingOreGoesDarkWhenDugInto(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.REDSTONE_ORE.defaultBlockState().setValue(RedStoneOreBlock.LIT, true));
		PixelActions.remove(tiny(helper, Items.NETHERITE_PICKAXE), region(helper, 0, 0, 0, 8));
		helper.assertTrue(grid(helper).count() == PixelGrid.VOLUME - 512, "not dug");
		helper.assertValueEqual(helper.getBlockState(BLOCK).getLightEmission(helper.getLevel(), helper.absolutePos(BLOCK)), 0, "light");
		helper.succeed();
	}

	/** Silk touch takes the ore itself, and does not turn something precious into more of it. */
	@GameTest(structure = EMPTY)
	public static void silkTouchTakesTheOre(GameTestHelper helper) {
		ItemStack silk = new ItemStack(Items.NETHERITE_PICKAXE);
		silk.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
		for (Block block : new Block[] {Blocks.IRON_ORE, Blocks.IRON_BLOCK}) {
			helper.setBlock(BLOCK, block);
			PixelGrid grid = grid(helper);
			ServerPlayer player = tiny(helper, Items.AIR);
			player.setItemInHand(InteractionHand.MAIN_HAND, silk.copy());
			int expected = 0;
			for (int i = 0; i < 64; i++) {
				expected += grid.get(i % 4, i / 16, i / 4 % 4).is(block) ? 1 : 0;
			}
			PixelActions.remove(player, region(helper, 0, 0, 0, 4));
			Item given = block == Blocks.IRON_ORE ? Items.IRON_ORE : Items.IRON_INGOT;
			helper.assertValueEqual(tinyCount(player, given), expected, "tiny " + given + " from " + block);
		}
		helper.succeed();
	}

	/** Ore is rock with flecks of ore in it, on the outside where the texture has them and inside as well. */
	@GameTest(structure = EMPTY)
	public static void oreIsRockWithFlecks(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.DIAMOND_ORE);
		PixelGrid grid = grid(helper);
		int ore = grid.count(Blocks.DIAMOND_ORE.defaultBlockState());
		helper.assertTrue(ore > 100 && ore < 1500, "flecks of ore: " + ore);
		helper.assertValueEqual(grid.count(Blocks.STONE.defaultBlockState()), 4096 - ore, "the rest is stone");
		helper.assertTrue(grid.mainMaterial().is(Blocks.DIAMOND_ORE), "it still breaks like ore");
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			helper.assertTrue(grid.get(i).is(Blocks.DIAMOND_ORE) == Ores.scatter(Blocks.DIAMOND_ORE.defaultBlockState(), helper.absolutePos(BLOCK)).get(i), "flecks are where the scatter says");
		}

		Pixels.write(helper.getLevel(), helper.absolutePos(BLOCK), grid);
		helper.assertBlockPresent(Blocks.DIAMOND_ORE, BLOCK);
		helper.setBlock(BLOCK, Blocks.DEEPSLATE_GOLD_ORE);
		helper.assertTrue(grid(helper).count(Blocks.DEEPSLATE.defaultBlockState()) > 2000, "deepslate ore is deepslate");

		// A fleck that is made up with rock does not bring the ore block back, or it could be dug out again and again.
		helper.setBlock(BLOCK, Blocks.DIAMOND_ORE);
		PixelGrid.Editor editor = grid(helper).edit();
		int fleck = 0;
		while (!grid.get(fleck).is(Blocks.DIAMOND_ORE)) {
			fleck++;
		}
		editor.set(fleck, Blocks.STONE.defaultBlockState());
		Pixels.write(helper.getLevel(), helper.absolutePos(BLOCK), editor.build());
		helper.assertTrue(helper.getBlockState(BLOCK).getBlock() instanceof PixelBlock, "ore with a fleck missing is not a block of ore");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void builtBlocksComeBackAsTheyWere(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.STONE);
		ServerPlayer player = tiny(helper, Items.IRON_PICKAXE);
		for (Item item : new Item[] {Items.GLASS, Items.DIAMOND_ORE, Items.STONE, Items.OAK_LOG}) {
			player.setItemInHand(InteractionHand.MAIN_HAND, TinyItem.shrink(new ItemStack(item, 2)));
			rightClick(player, top(helper, 4, 15, 4));
			helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "tiny " + item + " left after placing one");
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
			PixelActions.remove(player, new PixelRegion(helper.absolutePos(BLOCK.above()), PixelGrid.index(4, 0, 4), 1));
			helper.assertValueEqual(tinyCount(player, item), 1, "tiny " + item + " after taking it down");
			helper.assertValueEqual(tinyCount(player, Items.DIAMOND), 0, "diamonds");
			helper.assertValueEqual(tinyCount(player, Items.COBBLESTONE), 0, "cobblestone");
			player.getInventory().clearContent();
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void diggingInPartsAddsUpAndUndoes(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.STONE);
		ServerPlayer player = tiny(helper, Items.IRON_PICKAXE);
		PixelActions.remove(player, region(helper, 0, 8, 0, 8));
		PixelActions.remove(player, region(helper, 8, 8, 0, 4));
		helper.assertValueEqual(tinyCount(player, Items.COBBLESTONE), 576, "pieces from 512 and 64 pixels");
		PixelActions.undo(player);
		helper.assertValueEqual(tinyCount(player, Items.COBBLESTONE), 512, "pieces after undoing the second");
		PixelActions.remove(player, region(helper, 8, 8, 0, 1));
		helper.assertValueEqual(tinyCount(player, Items.COBBLESTONE), 513, "a piece from a single pixel");
		PixelActions.undo(player);
		PixelActions.undo(player);
		helper.assertValueEqual(tinyCount(player, Items.COBBLESTONE), 0, "pieces after undoing everything");
		helper.assertBlockPresent(Blocks.STONE, BLOCK);
		PixelActions.remove(player, region(helper, 0, 8, 0, 4));
		helper.assertValueEqual(tinyCount(player, Items.COBBLESTONE), 64, "digging again gives the same, so nothing was lost or made");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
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

	@GameTest(structure = EMPTY)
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

	@GameTest(structure = EMPTY)
	public static void undoReturnsEverything(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.STONE);
		ServerPlayer player = tiny(helper, Items.IRON_PICKAXE);
		PixelActions.dig(player, region(helper, 4, 12, 4, 4));
		helper.assertValueEqual(tinyCount(player, Items.COBBLESTONE), 64, "pieces after digging");
		player.getInventory().setSelectedSlot(player.getInventory().findSlotMatchingItem(TinyItem.shrink(new ItemStack(Items.COBBLESTONE))));
		rightClick(player, top(helper, 5, 11, 5));
		helper.assertValueEqual(tinyCount(player, Items.COBBLESTONE), 63, "pieces after placing");
		PixelActions.undo(player);
		helper.assertValueEqual(tinyCount(player, Items.COBBLESTONE), 64, "pieces after undoing the placing");
		PixelActions.undo(player);
		helper.assertValueEqual(tinyCount(player, Items.COBBLESTONE), 0, "pieces after undoing the digging");
		helper.assertBlockPresent(Blocks.STONE, BLOCK);
		PixelActions.undo(player);
		helper.assertBlockPresent(Blocks.STONE, BLOCK);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void wrongToolGivesNothing(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.DIAMOND_ORE);
		ServerPlayer player = tiny(helper, Items.WOODEN_PICKAXE);
		digEverything(player, helper);
		helper.assertValueEqual(tinyCount(player, Items.DIAMOND), 0, "diamonds with a wooden pickaxe");
		helper.assertTrue(tinyCount(player, Items.COBBLESTONE) > 100, "the rock around the ore is only rock");

		helper.setBlock(BLOCK, Blocks.DIAMOND_ORE);
		int flecks = grid(helper).count(Blocks.DIAMOND_ORE.defaultBlockState());
		player.getInventory().clearContent();
		helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(3.0)).forEach(ItemEntity::discard);
		player.setItemInHand(InteractionHand.MAIN_HAND, TinyItem.shrink(new ItemStack(Items.IRON_PICKAXE)));
		PixelActions.remove(player, region(helper, 4, 15, 4, 1));
		helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 1, "wear of the tiny pickaxe");
		digEverything(player, helper);
		helper.assertValueEqual(total(helper, player, Items.DIAMOND), flecks, "diamonds with a tiny iron pickaxe");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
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

	/** One pixel takes as many ticks as the game takes for a whole block with the same tool. */
	@GameTest(structure = EMPTY)
	public static void aPixelTakesAsLongAsABlock(GameTestHelper helper) {
		Object[][] cases = {{Blocks.STONE, Items.DIAMOND_PICKAXE, 6}, {Blocks.STONE, Items.AIR, 150}, {Blocks.DIRT, Items.AIR, 15}, {Blocks.OAK_PLANKS, Items.IRON_AXE, 10}};
		for (Object[] entry : cases) {
			helper.setBlock(BLOCK, (Block) entry[0]);
			ServerPlayer player = tiny(helper, (Item) entry[1]);
			helper.assertValueEqual(PixelActions.digTicks(player, grid(helper), region(helper, 8, 15, 8, 1)), (int) entry[2], "ticks for " + entry[0] + " with " + entry[1]);
		}
		helper.succeed();
	}

	/** Something slow does not hold up what you dig after it. */
	@GameTest(structure = EMPTY)
	public static void quickDigsAfterASlowOne(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.OBSIDIAN);
		ServerPlayer player = tiny(helper, Items.DIAMOND_PICKAXE);
		PixelActions.dig(player, region(helper, 4, 15, 8, 1));
		helper.assertValueEqual(grid(helper).count(), 4095, "pixels after the obsidian");
		helper.runAfterDelay(10, () -> {
			helper.setBlock(BLOCK, Blocks.STONE);
			PixelActions.dig(player, region(helper, 4, 15, 8, 1));
			helper.assertValueEqual(grid(helper).count(), 4095, "pixels after the stone");
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY)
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

	@GameTest(structure = EMPTY)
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

	@GameTest(structure = EMPTY)
	public static void bigPlayersGetNoPiecesFromADugBlock(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.STONE);
		PixelActions.dig(tiny(helper, Items.IRON_PICKAXE), region(helper, 4, 15, 4, 1));
		ServerPlayer big = survivor(helper, Items.IRON_PICKAXE);
		big.gameMode.destroyBlock(helper.absolutePos(BLOCK));
		helper.assertBlockPresent(Blocks.AIR, BLOCK);
		helper.assertValueEqual(dropped(helper, Items.COBBLESTONE), 1, "tiny cobblestone, only the dug pixel");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void piecesLieThereToBePickedUp(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.STONE);
		ServerPlayer player = tiny(helper, Items.IRON_PICKAXE);
		PixelActions.dig(player, region(helper, 4, 15, 4, 1));
		helper.assertValueEqual(player.getInventory().countItem(Items.IRON_PICKAXE), 1, "pickaxes");
		helper.assertTrue(player.getInventory().getNonEquipmentItems().stream().noneMatch(TinyItem::isTiny), "nothing goes into the inventory by itself");
		ItemEntity piece = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(2.0)).getFirst();
		helper.assertTrue(piece.getBbWidth() < 1.0F / 16.0F, "a piece smaller than a pixel, not " + piece.getBbWidth() + " wide");
		piece.setNoPickUpDelay();

		piece.setPos(player.position().add(0.25, 0.0, 0.0));
		player.doTick();
		helper.assertTrue(piece.isAlive(), "picked up from four pixels away");
		piece.setPos(player.position());
		player.doTick();
		helper.assertTrue(!piece.isAlive(), "a tiny player should pick it up");

		PixelActions.dig(player, region(helper, 8, 15, 8, 1));
		ItemEntity second = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(2.0)).getFirst();
		second.setNoPickUpDelay();
		ServerPlayer big = survivor(helper, Items.AIR);
		second.setPos(big.position().add(0.25, 0.0, 0.0));
		big.setShiftKeyDown(true);
		second.playerTouch(big);
		helper.assertTrue(!second.isAlive(), "a big player should pick it up too, crouching");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void undoTakesBackWhatStillLiesThere(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.STONE);
		ServerPlayer player = tiny(helper, Items.IRON_PICKAXE);
		PixelActions.dig(player, region(helper, 4, 12, 4, 4));
		helper.assertValueEqual(dropped(helper, Items.COBBLESTONE), 64, "pieces on the floor");
		PixelActions.undo(player);
		helper.assertBlockPresent(Blocks.STONE, BLOCK);
		helper.assertValueEqual(total(helper, player, Items.COBBLESTONE), 0, "pieces after undoing");
		helper.succeed();
	}

	/** How many tiny ones of something a player has and lie around, where what does not fit goes. */
	private static int total(GameTestHelper helper, ServerPlayer player, Item item) {
		return tinyCount(player, item) + dropped(helper, item);
	}

	/** How many tiny ones of something lie around the block. */
	private static int dropped(GameTestHelper helper, Item item) {
		ItemStack wanted = TinyItem.shrink(new ItemStack(item));
		return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(2.0)).stream()
			.filter(entity -> ItemStack.isSameItemSameComponents(entity.getItem(), wanted))
			.mapToInt(entity -> entity.getItem().getCount()).sum();
	}

	@GameTest(structure = EMPTY)
	public static void aBlockWithNothingMissingStaysABlock(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.OAK_STAIRS);
		ServerPlayer player = tiny(helper, Items.AIR);
		player.getAttribute(Attributes.BLOCK_INTERACTION_RANGE).setBaseValue(100.0);
		// Something built next to the stairs, in the empty part of the block.
		hold(player, Items.OAK_PLANKS, 2);
		rightClick(player, top(helper, 4, 7, 12));
		helper.assertTrue(helper.getBlockState(BLOCK).getBlock() instanceof PixelBlock, "the stairs have something built on them");
		ServerPlayer big = survivor(helper, Items.IRON_AXE);
		big.gameMode.destroyBlock(helper.absolutePos(BLOCK));
		helper.assertItemEntityCountIs(Items.OAK_STAIRS, BLOCK, 2.0, 1);
		helper.assertValueEqual(dropped(helper, Items.OAK_PLANKS), 1, "tiny planks that were built");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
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

	private static void finishGrowing(GameTestHelper helper, ServerPlayer player) {
		helper.assertTrue(TinySize.grow(player), "did not start to grow");
		TinySize.finishChanging(player);
		player.refreshDimensions();
	}

	@GameTest(structure = EMPTY)
	public static void growingWithoutRoomBurstsOut(GameTestHelper helper) {
		for (BlockPos pos : BlockPos.betweenClosed(1, 1, 1, 3, 4, 3)) {
			helper.setBlock(pos, Blocks.STONE);
		}
		helper.setBlock(2, 3, 2, Blocks.AIR);
		ServerPlayer player = tiny(helper, Items.AIR);
		player.setPos(helper.absoluteVec(new Vec3(2.5, 3.0, 2.5)));
		finishGrowing(helper, player);
		helper.assertFalse(TinySize.isTiny(player), "still tiny");
		helper.assertTrue(helper.getLevel().noCollision(player), "stuck in a wall");
		int left = 0;
		for (BlockPos pos : BlockPos.betweenClosed(1, 1, 1, 3, 4, 3)) {
			left += helper.getBlockState(pos).isAir() ? 0 : 1;
		}
		helper.assertValueEqual(left, 34, "blocks left, of which only the one overhead should go");
		helper.assertItemEntityPresent(Items.COBBLESTONE, new BlockPos(2, 3, 2), 3.0);

		TinySize.setScale(player, TinySize.TINY_SCALE);
		player.refreshDimensions();
		helper.setBlock(2, 4, 2, Blocks.BEDROCK);
		helper.setBlock(2, 2, 2, Blocks.BEDROCK);
		helper.assertFalse(TinySize.grow(player), "grew through bedrock");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aSpeckBurstsOutOfAPixel(GameTestHelper helper) {
		for (BlockPos pos : BlockPos.betweenClosed(1, 1, 1, 3, 4, 3)) {
			helper.setBlock(pos, Blocks.STONE);
		}
		ServerPlayer player = tiny(helper, Items.AIR);
		PixelActions.remove(player, PixelRegion.of(helper.absolutePos(BLOCK).multiply(16).offset(8, 8, 8)));
		int before = grid(helper).count();
		TinySize.setScale(player, TinySize.SPECK_SCALE);
		player.refreshDimensions();
		player.setPos(Vec3.atLowerCornerOf(helper.absolutePos(BLOCK)).add(8.5 / 16, 8.0 / 16, 8.5 / 16));
		finishGrowing(helper, player);
		helper.assertFalse(TinySize.isSpeck(player), "still a speck");
		helper.assertTrue(helper.getLevel().noCollision(player), "stuck in the stone");
		helper.assertValueEqual(before - grid(helper).count(), 1, "pixels that had to go");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void stairsKeepTheirShape(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.OAK_STAIRS);
		AABB before = helper.getBlockState(BLOCK).getShape(helper.getLevel(), helper.absolutePos(BLOCK)).bounds();
		helper.assertValueEqual(grid(helper).count(), 3072, "pixels in stairs");
		helper.assertValueEqual(grid(helper).shape().bounds(), before, "bounds");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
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

	@GameTest(structure = EMPTY)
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
		Vec3 middle = new Vec3(x + 0.5, y + 0.5, z + 0.5).add(Vec3.atLowerCornerOf(face.getUnitVec3i()).scale(0.5));
		rightClick(player, new BlockHitResult(Vec3.atLowerCornerOf(pos).add(middle.scale(1.0 / 16)), face, pos, false));
	}

	private static void hold(ServerPlayer player, Item item, int count) {
		player.setItemInHand(InteractionHand.MAIN_HAND, TinyItem.shrink(new ItemStack(item, count)));
	}

	private static BlockState above(GameTestHelper helper, int x, int y, int z) {
		return Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK.above())).get(x, y, z);
	}

	@GameTest(structure = EMPTY)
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

	@GameTest(structure = EMPTY)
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
		helper.assertTrue(above(helper, 4, 0, 6).is(Blocks.TORCH), "torches do not hang on torches, they stand beside them, not " + above(helper, 4, 0, 6));
		PixelGrid.Editor without = Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK.above())).edit();
		without.set(PixelGrid.index(4, 0, 6), Pixel.AIR);
		Pixels.write(helper.getLevel(), helper.absolutePos(BLOCK.above()), without.build());
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK.above()), PixelGrid.index(4, 0, 4), 1));
		helper.assertBlockPresent(Blocks.AIR, BLOCK.above());
		helper.assertValueEqual(tinyCount(player, Items.TORCH), 1, "torches after their wall is gone");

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

	@GameTest(structure = EMPTY)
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
		helper.assertTrue(grid.getSlot(0).getItem().isEmpty(), "tiny and normal planks together make nothing");
		for (int slot = 1; slot <= 4; slot++) {
			grid.getSlot(slot).set(ItemStack.EMPTY);
		}
		helper.succeed();
	}

	/** From an anvil and a log to a tiny iron pickaxe that digs ore, all at tiny size. */
	@GameTest(structure = EMPTY)
	public static void toolsFromTinyIron(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.ANVIL);
		int anvil = grid(helper).count();
		ServerPlayer player = tiny(helper, Items.STONE_PICKAXE);
		digEverything(player, helper);
		helper.setBlock(BLOCK, Blocks.OAK_LOG);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
		PixelActions.remove(player, region(helper, 0, 0, 0, 2));
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		helper.assertValueEqual(tinyCount(player, Items.IRON_INGOT), anvil, "tiny iron from the anvil");

		var grid = player.inventoryMenu;
		grid.getSlot(1).set(TinyItem.shrink(new ItemStack(Items.OAK_PLANKS)));
		grid.getSlot(3).set(TinyItem.shrink(new ItemStack(Items.OAK_PLANKS)));
		helper.assertTrue(ItemStack.matches(grid.getSlot(0).getItem(), TinyItem.shrink(new ItemStack(Items.STICK, 4))), "tiny sticks, not " + grid.getSlot(0).getItem());
		grid.quickMoveStack(player, 0);

		CraftingMenu table = new CraftingMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(BLOCK)));
		for (int slot = 1; slot <= 3; slot++) {
			table.getSlot(slot).set(TinyItem.shrink(new ItemStack(Items.IRON_INGOT)));
		}
		table.getSlot(5).set(TinyItem.shrink(new ItemStack(Items.STICK)));
		table.getSlot(8).set(TinyItem.shrink(new ItemStack(Items.STICK)));
		ItemStack made = table.getSlot(0).getItem();
		helper.assertTrue(TinyItem.isTiny(made) && TinyItem.grow(made).is(Items.IRON_PICKAXE), "a tiny iron pickaxe, not " + made);
		table.quickMoveStack(player, 0);
		helper.assertTrue(table.getSlot(1).getItem().isEmpty() && table.getSlot(5).getItem().isEmpty(), "the iron and sticks are used up");

		int slot = player.getInventory().findSlotMatchingItem(TinyItem.shrink(new ItemStack(Items.IRON_PICKAXE)));
		helper.assertTrue(slot >= 0, "the pickaxe is in the inventory");
		// The anvil was a lot of iron, so the pickaxe may not be in the hotbar.
		ItemStack pickaxe = player.getInventory().removeItemNoUpdate(slot);
		player.getInventory().clearContent();
		player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe);
		helper.setBlock(BLOCK, Blocks.DIAMOND_ORE);
		digEverything(player, helper);
		helper.assertTrue(total(helper, player, Items.DIAMOND) > 100, "diamonds dug with the tiny iron pickaxe");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void tinyItemsComeBackTheSame(GameTestHelper helper) {
		for (Item item : new Item[] {Items.DIAMOND_PICKAXE, Items.OAK_PLANKS, Items.APPLE, Items.IRON_CHESTPLATE, Items.DRAGON_EGG}) {
			ItemStack normal = new ItemStack(item);
			ItemStack tiny = TinyItem.shrink(normal);
			helper.assertTrue(!ItemStack.isSameItem(tiny, normal), item + " should turn into something else");
			helper.assertTrue(ItemStack.matches(TinyItem.grow(tiny), normal), item + " should be the same after growing");
			var saving = helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
			var saved = ItemStack.CODEC.encodeStart(saving, tiny).getOrThrow();
			helper.assertTrue(ItemStack.matches(ItemStack.CODEC.parse(saving, saved).getOrThrow(), tiny), item + " should be the same after saving");
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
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
