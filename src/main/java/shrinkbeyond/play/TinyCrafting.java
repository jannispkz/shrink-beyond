package shrinkbeyond.play;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;

/**
 * Tiny things are crafted like normal ones, and what you get of them is tiny. A grid with both sizes in it makes
 * nothing, or the normal things would be used up for something tiny.
 */
public final class TinyCrafting {
	/** The items each player already learned the recipes for since they joined. */
	private static final Map<UUID, Set<Item>> KNOWN = new HashMap<>();

	private TinyCrafting() {
	}

	public static boolean isTiny(List<ItemStack> ingredients) {
		return ingredients.stream().anyMatch(TinyItem::isTiny);
	}

	/** Recipes only know normal items. A mixed grid is left as it is, which no recipe knows. */
	public static CraftingInput grow(CraftingInput input) {
		boolean allTiny = isTiny(input.items()) && input.items().stream().allMatch(stack -> stack.isEmpty() || TinyItem.isTiny(stack));
		return allTiny ? CraftingInput.of(input.width(), input.height(), input.items().stream().map(TinyItem::grow).toList()) : input;
	}

	/** Having something tiny unlocks the same recipes as having a normal one. */
	public static void learnRecipes(ServerPlayer player, ItemStack stack) {
		ItemStack normal = TinyItem.grow(stack);
		if (TinyItem.isTiny(stack) && KNOWN.computeIfAbsent(player.getUUID(), id -> new HashSet<>()).add(normal.getItem())) {
			List<RecipeHolder<?>> recipes = new ArrayList<>(player.server.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING));
			recipes.addAll(player.server.getRecipeManager().getAllRecipesFor(RecipeType.SMELTING));
			recipes.addAll(player.server.getRecipeManager().getAllRecipesFor(RecipeType.SMOKING));
			recipes.addAll(player.server.getRecipeManager().getAllRecipesFor(RecipeType.BLASTING));
			recipes.removeIf(recipe -> recipe.value().getIngredients().stream().noneMatch(ingredient -> ingredient.test(normal)));
			player.awardRecipes(recipes);
		}
	}

	static void forget(Player player) {
		KNOWN.remove(player.getUUID());
	}

	/** A crafting table made of a single pixel. */
	public static void openTable(Player player, PixelRegion pixel) {
		player.openMenu(new SimpleMenuProvider(
			(id, inventory, opener) -> new Table(id, inventory, ContainerLevelAccess.create(player.level(), pixel.pos()), pixel),
			Component.translatable("container.crafting")
		));
	}

	private static final class Table extends CraftingMenu {
		private final PixelRegion pixel;

		Table(int id, Inventory inventory, ContainerLevelAccess access, PixelRegion pixel) {
			super(id, inventory, access);
			this.pixel = pixel;
		}

		@Override
		public boolean stillValid(Player player) {
			BlockPos pos = this.pixel.pos();
			PixelGrid grid = Pixels.read(player.level(), pos);
			return grid != null && grid.get(this.pixel.corner()).is(Blocks.CRAFTING_TABLE) && PixelActions.canReach(player, this.pixel);
		}
	}
}
