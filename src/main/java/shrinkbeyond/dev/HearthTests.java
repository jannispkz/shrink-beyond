package shrinkbeyond.dev;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTest;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.interact.Fixtures;
import shrinkbeyond.interact.Hideouts;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.play.DugBlock;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;

/** Campfires and hives of the normal size, taken apart and used by tiny players. */
@GameTestNamespace(ShrinkBeyond.ID)
public class HearthTests {
	private static final String EMPTY = Testing.EMPTY;
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);

	private static BlockState state(GameTestHelper helper) {
		return helper.getLevel().getBlockState(helper.absolutePos(BLOCK));
	}

	private static boolean isLit(GameTestHelper helper) {
		return state(helper).getValue(CampfireBlock.LIT);
	}

	private static void dig(ServerPlayer player, GameTestHelper helper, int x, int y, int z) {
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(x, y, z), 1));
	}

	/** Takes out all pixels of a box, as long as there is a campfire. */
	private static void cut(GameTestHelper helper, int fromX, int fromY, int fromZ, int toX, int toY, int toZ) {
		for (int y = fromY; y < toY; y++) {
			for (int z = fromZ; z < toZ; z++) {
				for (int x = fromX; x < toX; x++) {
					if (state(helper).getBlock() instanceof CampfireBlock) {
						Fixtures.dig(helper.getLevel(), new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(x, y, z), 1), null);
					}
				}
			}
		}
	}

	private static List<ItemStack> lying(GameTestHelper helper) {
		return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(2.0)).stream().map(ItemEntity::getItem).toList();
	}

	private static int lying(GameTestHelper helper, ItemStack wanted) {
		return lying(helper).stream().filter(stack -> ItemStack.isSameItemSameComponents(stack, wanted)).mapToInt(ItemStack::getCount).sum();
	}

	private static ItemStack silkAxe(GameTestHelper helper) {
		ItemStack axe = new ItemStack(Items.IRON_AXE);
		axe.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
		return axe;
	}

	// Campfires

	@GameTest(structure = EMPTY)
	public static void aCampfireBurnsUntilItsEmbersAreGone(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.STONE);
		helper.setBlock(BLOCK, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.FACING, Direction.EAST));
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, -1, 0, 8), Items.AIR);
		Testing.hold(player, Items.IRON_AXE, 1);
		// Facing east, the two logs at the bottom lie from east to west.
		dig(player, helper, 0, 0, 2);
		helper.assertValueEqual(Testing.tinyCount(player, Items.OAK_PLANKS), 1, "wood of a log");
		dig(player, helper, 0, 0, 8);
		helper.assertValueEqual(Testing.tinyCount(player, Items.CHARCOAL), 1, "charcoal of the embers");
		helper.assertTrue(isLit(helper), "it still burns");

		cut(helper, 0, 0, 5, 16, 1, 11);
		helper.assertTrue(!isLit(helper), "nothing is left to burn");
		Testing.hold(player, Items.FLINT_AND_STEEL, 1);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.WEST, 0, 5, 3));
		helper.assertTrue(!isLit(helper), "nothing is left to light");
		helper.setBlock(BLOCK, state(helper).setValue(CampfireBlock.LIT, true));
		helper.assertTrue(!isLit(helper), "not by anything else either");

		Testing.hold(player, Items.CHARCOAL, 1);
		Testing.rightClick(player, Testing.hit(helper, BLOCK.below(), Direction.UP, 0.5, 16, 8.5));
		Testing.hold(player, Items.FLINT_AND_STEEL, 1);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.WEST, 0, 5, 3));
		helper.assertTrue(isLit(helper), "with a bit of charcoal it burns again");
		helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 1, "wear on the lighter");
		Testing.hold(player, Items.IRON_SHOVEL, 1);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.WEST, 0, 5, 3));
		helper.assertTrue(!isLit(helper), "a tiny shovel puts it out");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void tinyPlayersFitBetweenTheLogs(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.FACING, Direction.SOUTH).setValue(CampfireBlock.LIT, false));
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8, 1, 8), Items.AIR);
		helper.assertTrue(helper.getLevel().noCollision(player), "on the embers");
		Testing.move(helper, player, Testing.pixel(BLOCK, 8, 1, 3));
		helper.assertTrue(helper.getLevel().noCollision(player), "under a log");
		Testing.move(helper, player, Testing.pixel(BLOCK, 3, 1, 8));
		helper.assertTrue(!helper.getLevel().noCollision(player), "not in a log");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void tinyFoodCooksOnABigCampfire(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.STONE);
		helper.setBlock(BLOCK, Blocks.CAMPFIRE);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, -1, 0, 8), Items.AIR);
		Testing.hold(player, Items.BEEF, 2);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.WEST, 0, 5, 3));
		helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "beef left in the hand");
		CampfireBlockEntity fire = (CampfireBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(BLOCK));
		var recipes = RecipeManager.createCheck(RecipeType.CAMPFIRE_COOKING);
		for (int i = 0; i < 600; i++) {
			CampfireBlockEntity.cookTick(helper.getLevel(), helper.absolutePos(BLOCK), state(helper), fire, recipes);
		}
		helper.assertValueEqual(lying(helper, TinyItem.shrink(new ItemStack(Items.COOKED_BEEF))), 1, "tiny cooked beef");
		helper.assertValueEqual(lying(helper).size(), 1, "things lying around");
		helper.assertTrue(fire.getItems().stream().allMatch(ItemStack::isEmpty), "nothing is left on it");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void foodFallsWithTheLogUnderIt(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.FACING, Direction.SOUTH));
		CampfireBlockEntity fire = (CampfireBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(BLOCK));
		fire.getItems().set(0, new ItemStack(Items.BEEF));
		fire.getItems().set(2, new ItemStack(Items.CHICKEN));
		cut(helper, 0, 6, 1, 6, 7, 4);
		helper.assertTrue(!fire.getItems().get(0).isEmpty(), "a row of wood holds it");
		cut(helper, 0, 6, 4, 6, 7, 5);
		helper.assertTrue(fire.getItems().get(0).isEmpty(), "it fell");
		helper.assertValueEqual(lying(helper, new ItemStack(Items.BEEF)), 1, "beef");
		helper.assertTrue(!fire.getItems().get(2).isEmpty(), "the other one is still there");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aDugCampfireComesBackWithSilkTouchOnly(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.STONE);
		ServerPlayer big = Testing.survivor(helper, Vec3.atBottomCenterOf(BLOCK.west().west()), Items.IRON_AXE);
		helper.setBlock(BLOCK, Blocks.CAMPFIRE);
		cut(helper, 0, 6, 1, 4, 7, 5);
		big.gameMode.destroyBlock(helper.absolutePos(BLOCK));
		helper.assertValueEqual(lying(helper, new ItemStack(Items.CHARCOAL)), 2, "charcoal");
		helper.assertValueEqual(lying(helper).size(), 1, "stacks lying around");
		helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(2.0)).forEach(ItemEntity::discard);

		helper.setBlock(BLOCK, Blocks.CAMPFIRE);
		cut(helper, 5, 0, 0, 11, 1, 16);
		big.setItemInHand(InteractionHand.MAIN_HAND, silkAxe(helper));
		big.gameMode.destroyBlock(helper.absolutePos(BLOCK));
		List<ItemStack> found = lying(helper);
		helper.assertTrue(found.size() == 1 && found.getFirst().is(DugBlock.ITEM.get()), "one dug campfire: " + found);
		big.setItemInHand(InteractionHand.MAIN_HAND, found.getFirst().copy());
		Testing.rightClick(big, Testing.hit(helper, BLOCK.below(), Direction.UP, 8, 16, 8));
		helper.assertBlockPresent(Blocks.CAMPFIRE, BLOCK);
		helper.assertTrue(!isLit(helper), "without embers it goes down unlit");
		helper.succeed();
	}

	// Hives

	private static void hive(GameTestHelper helper, Block block, int bees) {
		helper.setBlock(BLOCK, block.defaultBlockState().setValue(BeehiveBlock.FACING, Direction.NORTH).setValue(BeehiveBlock.HONEY_LEVEL, 3));
		for (int i = 0; i < bees; i++) {
			home(helper).storeBee(BeehiveBlockEntity.Occupant.create(0));
		}
	}

	private static BeehiveBlockEntity home(GameTestHelper helper) {
		return (BeehiveBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(BLOCK));
	}

	@GameTest(structure = EMPTY)
	public static void aHiveIsPlanksAndCombAndFullOfBees(GameTestHelper helper) {
		hive(helper, Blocks.BEEHIVE, 2);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, -1, 8, 8), Items.AIR);
		dig(player, helper, 0, 8, 8);
		helper.assertValueEqual(Testing.tinyCount(player, Items.OAK_PLANKS), 1, "planks of the outside");
		List<Bee> bees = helper.getLevel().getEntitiesOfClass(Bee.class, new AABB(helper.absolutePos(BLOCK)).inflate(3.0));
		helper.assertValueEqual(bees.size(), 2, "bees that came out");
		helper.assertTrue(bees.stream().anyMatch(bee -> bee.getTarget() == player), "they mind");
		bees.forEach(Bee::discard);

		dig(player, helper, 1, 8, 8);
		helper.assertValueEqual(Testing.tinyCount(player, Items.HONEYCOMB), 1, "comb of the inside");
		BlockState state = state(helper);
		helper.assertTrue(state.is(Blocks.BEEHIVE) && state.getValue(BeehiveBlock.HONEY_LEVEL) == 3, "it is still the same hive: " + state);
		PixelGrid left = Shells.pixels(helper.getLevel(), helper.absolutePos(BLOCK), state);
		helper.assertTrue(!left.isFilled(0, 8, 8) && !left.isFilled(1, 8, 8) && left.isFilled(0, 9, 8), "a hole right through");
		helper.assertTrue(
			!TinyShapes.of(state, helper.getLevel(), helper.absolutePos(BLOCK)).toAabbs().stream().anyMatch(box -> box.contains(0.5 / 16, 8.5 / 16, 8.5 / 16)),
			"and nothing to bump into"
		);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void smokeKeepsTheBeesCalm(GameTestHelper helper) {
		hive(helper, Blocks.BEE_NEST, 2);
		helper.setBlock(BLOCK.below(), Blocks.CAMPFIRE);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, -1, 8, 8), Items.AIR);
		dig(player, helper, 0, 8, 8);
		helper.assertValueEqual(Testing.tinyCount(player, Items.HONEYCOMB), 1, "a nest is all comb");
		helper.assertValueEqual(home(helper).getOccupantCount(), 2, "bees still at home");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aHoledHiveKeepsItsHolesAndItsBees(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.STONE);
		hive(helper, Blocks.BEEHIVE, 2);
		Hideouts.dig(helper.getLevel(), home(helper), new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(0, 8, 8), 4));
		int holes = Shells.dug(home(helper)).cardinality();
		ServerPlayer big = Testing.survivor(helper, Vec3.atBottomCenterOf(BLOCK.west().west()), Items.AIR);
		big.setItemInHand(InteractionHand.MAIN_HAND, silkAxe(helper));
		big.gameMode.destroyBlock(helper.absolutePos(BLOCK));
		List<ItemStack> found = lying(helper);
		helper.assertTrue(holes > 1 && found.size() == 1 && found.getFirst().is(DugBlock.ITEM.get()), "one dug hive: " + found);
		big.setItemInHand(InteractionHand.MAIN_HAND, found.getFirst().copy());
		Testing.rightClick(big, Testing.hit(helper, BLOCK.below(), Direction.UP, 8, 16, 8));
		helper.assertBlockPresent(Blocks.BEEHIVE, BLOCK);
		helper.assertValueEqual(Shells.dug(home(helper)).cardinality(), holes, "holes");
		helper.assertValueEqual(home(helper).getOccupantCount(), 2, "bees");
		helper.assertValueEqual(state(helper).getValue(BeehiveBlock.HONEY_LEVEL), 3, "honey");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aHiveWithoutCombStaysEmptyAndCanBeDugAway(GameTestHelper helper) {
		hive(helper, Blocks.BEEHIVE, 1);
		PixelGrid whole = Shells.whole(state(helper));
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			if (whole.get(i).is(Blocks.HONEYCOMB_BLOCK)) {
				helper.assertTrue(!home(helper).isFull(), "there is still comb");
				Hideouts.dig(helper.getLevel(), home(helper), new PixelRegion(helper.absolutePos(BLOCK), i, 1));
			}
		}
		helper.assertTrue(home(helper).isFull(), "no bee wants in");
		helper.assertValueEqual(home(helper).getOccupantCount(), 1, "the one in there stays");
		for (int i = 0; i < PixelGrid.VOLUME && state(helper).is(Blocks.BEEHIVE); i++) {
			Hideouts.dig(helper.getLevel(), home(helper), new PixelRegion(helper.absolutePos(BLOCK), i, 1));
		}
		helper.assertBlockPresent(Blocks.AIR, BLOCK);
		List<Bee> bees = helper.getLevel().getEntitiesOfClass(Bee.class, new AABB(helper.absolutePos(BLOCK)).inflate(3.0));
		helper.assertValueEqual(bees.size(), 1, "the bee that lived there");
		bees.forEach(Bee::discard);
		helper.succeed();
	}
}
