package shrinkbeyond.dev;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.TinyFurnace;
import shrinkbeyond.play.TinyItem;

/** The little work stations. */
@GameTestHolder(ShrinkBeyond.ID)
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
		Vec3 at = new Vec3(x + 0.5, y + 0.5, z + 0.5).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5));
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
	@GameTest(template = EMPTY, timeoutTicks = 400, batch = "slow")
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

	@GameTest(template = EMPTY, timeoutTicks = 400, batch = "slow")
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
			// Gold is worth one for every piece.
			helper.assertValueEqual(experienceAround(helper) - before, 2, "experience");
			helper.assertValueEqual(Testing.tinyCount(player, Items.GOLD_INGOT), 2, "ingots in the pockets");
			helper.succeed();
		});
	}
}
