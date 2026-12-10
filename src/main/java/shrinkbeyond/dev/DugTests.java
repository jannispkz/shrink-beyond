package shrinkbeyond.dev;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.DugBlock;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;

/** What a normal sized player gets for breaking something with holes in it. */
@GameTestHolder(ShrinkBeyond.ID)
public class DugTests {
	private static final String EMPTY = Testing.EMPTY;
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);

	private static Component named(Block block) {
		return Component.translatable("item.shrinkbeyond.dug.name", block.getName());
	}

	private static ServerPlayer big(GameTestHelper helper, Item tool) {
		return Testing.survivor(helper, Vec3.atBottomCenterOf(BLOCK.above()), tool);
	}

	private static ServerPlayer silky(GameTestHelper helper) {
		ServerPlayer player = big(helper, Items.IRON_PICKAXE);
		player.getMainHandItem().enchant(
			helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1
		);
		return player;
	}

	private static List<ItemStack> lying(GameTestHelper helper) {
		return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(2.0)).stream()
			.map(ItemEntity::getItem).toList();
	}

	private static int count(GameTestHelper helper, Item item) {
		return lying(helper).stream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
	}

	private static List<ItemStack> picked(GameTestHelper helper) {
		return lying(helper).stream().filter(stack -> stack.is(DugBlock.ITEM.get())).toList();
	}

	private static void clear(GameTestHelper helper) {
		helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(2.0)).forEach(ItemEntity::discard);
	}

	private static CompoundTag pixels(GameTestHelper helper) {
		return Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).save();
	}

	/** Takes out the first pixel of this material. */
	private static void scratch(GameTestHelper helper, Block material, boolean all) {
		PixelGrid grid = Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK));
		PixelGrid.Editor editor = grid.edit();
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			if (grid.get(i).is(material)) {
				editor.set(i, Pixel.AIR);
				if (!all) {
					break;
				}
			}
		}
		Pixels.write(helper.getLevel(), helper.absolutePos(BLOCK), editor.build());
	}

	private static void breakIt(GameTestHelper helper, ServerPlayer player) {
		player.gameMode.destroyBlock(helper.absolutePos(BLOCK));
		helper.assertBlockPresent(Blocks.AIR, BLOCK);
	}

	private static void putDown(GameTestHelper helper, ServerPlayer player, ItemStack stack) {
		player.setItemInHand(InteractionHand.MAIN_HAND, stack);
		Testing.rightClick(player, Testing.hit(helper, BLOCK.below(), Direction.UP, 8, 16, 8));
	}

	@GameTest(template = EMPTY)
	public static void aDugBlockOfIronComesBackWithItsHoles(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.STONE);
		helper.setBlock(BLOCK, Blocks.IRON_BLOCK);
		ServerPlayer player = Testing.tiny(helper, Vec3.atBottomCenterOf(BLOCK.above()), Items.IRON_PICKAXE);
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(4, 15, 4), 1));
		CompoundTag before = pixels(helper);
		clear(helper);

		ServerPlayer big = big(helper, Items.IRON_PICKAXE);
		breakIt(helper, big);
		helper.assertValueEqual(lying(helper).size(), 1, "things lying there");
		ItemStack block = picked(helper).getFirst().copy();
		helper.assertValueEqual(block.getHoverName(), named(Blocks.IRON_BLOCK), "name");

		CraftingInput input = CraftingInput.of(1, 1, List.of(block));
		ItemStack made = helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
			.map(recipe -> recipe.value().assemble(input, helper.getLevel().registryAccess())).orElse(ItemStack.EMPTY);
		helper.assertTrue(made.is(Items.IRON_INGOT) && made.getCount() == 8, "eight ingots, not " + made);

		clear(helper);
		putDown(helper, player, block.copy());
		helper.assertBlockPresent(Blocks.AIR, BLOCK);
		helper.assertTrue(!player.getMainHandItem().isEmpty(), "a tiny player cannot put it down");

		putDown(helper, big, block);
		helper.assertTrue(pixels(helper).equals(before), "put down with the same hole");
		helper.assertTrue(big.getMainHandItem().isEmpty(), "it went out of the hand");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void stoneNeedsSilkTouchToKeepItsHoles(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.STONE);
		scratch(helper, Blocks.STONE, false);
		breakIt(helper, big(helper, Items.IRON_PICKAXE));
		helper.assertTrue(picked(helper).isEmpty() && count(helper, Items.COBBLESTONE) <= 1, "cobblestone or nothing: " + lying(helper));

		clear(helper);
		helper.setBlock(BLOCK, Blocks.STONE);
		scratch(helper, Blocks.STONE, false);
		breakIt(helper, silky(helper));
		helper.assertValueEqual(lying(helper).size(), 1, "things lying there");
		helper.assertValueEqual(picked(helper).getFirst().getHoverName(), named(Blocks.STONE), "name");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void oreGivesNothingOnceTheOreIsGone(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.DIAMOND_ORE);
		scratch(helper, Blocks.STONE, false);
		breakIt(helper, big(helper, Items.IRON_PICKAXE));
		helper.assertValueEqual(count(helper, Items.DIAMOND), 1, "diamonds with all the ore still in");

		clear(helper);
		helper.setBlock(BLOCK, Blocks.DIAMOND_ORE);
		scratch(helper, Blocks.DIAMOND_ORE, true);
		breakIt(helper, big(helper, Items.IRON_PICKAXE));
		helper.assertTrue(count(helper, Items.DIAMOND) == 0 && picked(helper).isEmpty(), "no diamonds with the ore taken out: " + lying(helper));
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void whatBreaksWithoutAPlayerLeavesTheSameThings(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.STONE);
		PixelGrid.Editor editor = PixelGrid.EMPTY.edit();
		editor.set(PixelGrid.index(3, 0, 3), Pixel.built(Blocks.TORCH.defaultBlockState()));
		editor.set(PixelGrid.index(5, 0, 3), Pixel.built(Blocks.TORCH.defaultBlockState()));
		// Needs a pickaxe from a player, but nothing from anything else.
		editor.set(PixelGrid.index(7, 0, 3), Pixel.built(Blocks.IRON_BLOCK.defaultBlockState()));
		Pixels.write(helper.getLevel(), helper.absolutePos(BLOCK), editor.build());
		helper.getLevel().destroyBlock(helper.absolutePos(BLOCK), true);
		helper.assertTrue(picked(helper).isEmpty() && lying(helper).stream().allMatch(TinyItem::isTiny), "little things: " + lying(helper));
		helper.assertValueEqual(lying(helper).stream().mapToInt(ItemStack::getCount).sum(), 3, "little things lying there");

		clear(helper);
		helper.setBlock(BLOCK, Blocks.OAK_PLANKS);
		scratch(helper, Blocks.OAK_PLANKS, false);
		CompoundTag dug = pixels(helper);
		helper.getLevel().destroyBlock(helper.absolutePos(BLOCK), true);
		helper.assertValueEqual(lying(helper).size(), 1, "things lying there");
		helper.assertValueEqual(picked(helper).getFirst().getHoverName(), named(Blocks.OAK_PLANKS), "name");
		ItemStack planks = picked(helper).getFirst().copy();
		clear(helper);
		putDown(helper, big(helper, Items.AIR), planks);
		helper.assertTrue(pixels(helper).equals(dug), "put down with the same hole");

		clear(helper);
		helper.setBlock(BLOCK, Blocks.COBBLESTONE);
		scratch(helper, Blocks.COBBLESTONE, true);
		helper.getLevel().destroyBlock(helper.absolutePos(BLOCK), true);
		helper.assertTrue(lying(helper).isEmpty(), "nothing left of it, nothing to get: " + lying(helper));
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void littleBuildsNeedSilkTouchToBeCarried(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.STONE);
		PixelGrid.Editor editor = PixelGrid.EMPTY.edit();
		editor.set(PixelGrid.index(3, 0, 3), Pixel.built(Blocks.TORCH.defaultBlockState()));
		editor.set(PixelGrid.index(5, 0, 3), Pixel.built(Blocks.TORCH.defaultBlockState()));
		PixelGrid build = editor.build();

		Pixels.write(helper.getLevel(), helper.absolutePos(BLOCK), build);
		breakIt(helper, big(helper, Items.AIR));
		helper.assertTrue(picked(helper).isEmpty(), "by hand they come back one by one");
		helper.assertValueEqual(lying(helper).stream().filter(TinyItem::isTiny).mapToInt(ItemStack::getCount).sum(), 2, "tiny torches");

		clear(helper);
		Pixels.write(helper.getLevel(), helper.absolutePos(BLOCK), build);
		ServerPlayer player = silky(helper);
		breakIt(helper, player);
		helper.assertValueEqual(lying(helper).size(), 1, "things lying there");
		ItemStack carried = picked(helper).getFirst().copy();
		helper.assertValueEqual(carried.getHoverName(), Component.translatable("item.shrinkbeyond.dug.build"), "name");
		clear(helper);
		putDown(helper, player, carried);
		helper.assertTrue(pixels(helper).equals(build.save()), "put down as it was");
		helper.succeed();
	}
}
