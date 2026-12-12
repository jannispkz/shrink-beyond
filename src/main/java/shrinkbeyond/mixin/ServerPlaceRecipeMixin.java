package shrinkbeyond.mixin;

import it.unimi.dsi.fastutil.ints.IntList;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.recipebook.ServerPlaceRecipe;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyFurnace;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

@Mixin(ServerPlaceRecipe.class)
abstract class ServerPlaceRecipeMixin {
	@Shadow
	protected RecipeBookMenu<?, ?> menu;

	@Shadow
	protected Inventory inventory;

	/** Whether the recipe being laid out is made of the tiny things or the normal ones. */
	@Unique
	private boolean shrinkbeyond$tinyOnes;

	/**
	 * A recipe is laid out in one size, or the normal things in it would be used up to make something tiny. Tiny things
	 * come first, unless the grid already holds the normal ones.
	 */
	@Redirect(method = "recipeClicked", at = @At(
		value = "INVOKE", target = "Lnet/minecraft/world/entity/player/StackedContents;canCraft(Lnet/minecraft/world/item/crafting/Recipe;Lit/unimi/dsi/fastutil/ints/IntList;)Z"
	))
	private boolean shrinkbeyond$pickOneSize(StackedContents contents, Recipe<?> recipe, IntList used) {
		if (!TinySize.usesTinyThings(this.inventory.player) || this.menu instanceof AbstractFurnaceMenu) {
			return contents.canCraft(recipe, used);
		}
		List<ItemStack> grid = IntStream.range(0, this.menu.getGridWidth() * this.menu.getGridHeight() + 1)
			.filter(slot -> slot != this.menu.getResultSlotIndex())
			.mapToObj(slot -> this.menu.getSlot(slot).getItem())
			.filter(stack -> !stack.isEmpty())
			.toList();
		boolean normalFirst = !grid.isEmpty() && grid.stream().noneMatch(TinyItem::isTiny);
		for (boolean tiny : new boolean[] {!normalFirst, normalFirst}) {
			contents.clear();
			Stream.concat(this.inventory.items.stream(), grid.stream())
				.filter(stack -> TinyItem.isTiny(stack) == tiny)
				.forEach(stack -> contents.accountSimpleStack(TinyItem.grow(stack)));
			if (contents.canCraft(recipe, used)) {
				this.shrinkbeyond$tinyOnes = tiny;
				return true;
			}
		}
		return false;
	}

	/** All tiny things are the same item, so the game would count on putting two kinds of them away in one slot. */
	@Redirect(method = "testClearGrid", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;isSameItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z"))
	private boolean shrinkbeyond$keepKindsApart(ItemStack first, ItemStack second) {
		return ItemStack.isSameItem(first, second) && !TinyItem.areDifferent(first, second);
	}

	/** And it is handed out in that size. The little furnaces only take tiny things. */
	@Redirect(method = "moveItemToGrid", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;findSlotMatchingUnusedItem(Lnet/minecraft/world/item/ItemStack;)I"))
	private int shrinkbeyond$useOneSize(Inventory inventory, ItemStack wanted) {
		boolean tiny = this.menu instanceof TinyFurnace.Little
			|| TinySize.usesTinyThings(inventory.player) && !(this.menu instanceof AbstractFurnaceMenu) && this.shrinkbeyond$tinyOnes;
		return inventory.findSlotMatchingUnusedItem(tiny ? TinyItem.shrink(wanted) : wanted);
	}
}
