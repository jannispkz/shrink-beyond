package shrinkbeyond.mixin;

import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.recipebook.ServerPlaceRecipe;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyFurnace;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** The recipe book lays out recipes with tiny things too. */
@Mixin(ServerPlaceRecipe.class)
abstract class ServerPlaceRecipeMixin {
	@Shadow
	@Final
	private Inventory inventory;

	@Shadow
	@Final
	private List<Slot> inputGridSlots;

	/** Whether the recipe being laid out is made of the tiny things or the normal ones. */
	@Unique
	private boolean shrinkbeyond$tinyOnes;

	@Unique
	private boolean shrinkbeyond$inAFurnace() {
		return this.inventory.player.containerMenu instanceof AbstractFurnaceMenu;
	}

	/**
	 * A recipe is laid out in one size, or the normal things in it would be used up to make something tiny. Tiny things
	 * come first, unless the grid already holds the normal ones.
	 */
	@Redirect(method = "tryPlaceRecipe", at = @At(
		value = "INVOKE",
		target = "Lnet/minecraft/world/entity/player/StackedItemContents;canCraft(Lnet/minecraft/world/item/crafting/Recipe;Lnet/minecraft/world/entity/player/StackedContents$Output;)Z"
	))
	private boolean shrinkbeyond$pickOneSize(StackedItemContents contents, Recipe<?> recipe, StackedContents.Output<Holder<Item>> used) {
		if (!TinySize.usesTinyThings(this.inventory.player) || this.shrinkbeyond$inAFurnace()) {
			return contents.canCraft(recipe, used);
		}
		List<ItemStack> grid = this.inputGridSlots.stream().map(Slot::getItem).filter(stack -> !stack.isEmpty()).toList();
		boolean normalFirst = !grid.isEmpty() && grid.stream().noneMatch(TinyItem::isTiny);
		for (boolean tiny : new boolean[] {!normalFirst, normalFirst}) {
			contents.clear();
			Stream.concat(this.inventory.getNonEquipmentItems().stream(), grid.stream())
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
	@Redirect(method = "moveItemToGrid", at = @At(
		value = "INVOKE",
		target = "Lnet/minecraft/world/entity/player/Inventory;findSlotMatchingCraftingIngredient(Lnet/minecraft/core/Holder;Lnet/minecraft/world/item/ItemStack;)I"
	))
	private int shrinkbeyond$useOneSize(Inventory inventory, Holder<Item> wanted, ItemStack there) {
		boolean tiny = inventory.player.containerMenu instanceof TinyFurnace.Little
			|| TinySize.usesTinyThings(inventory.player) && !this.shrinkbeyond$inAFurnace() && this.shrinkbeyond$tinyOnes;
		if (!tiny) {
			return inventory.findSlotMatchingCraftingIngredient(wanted, there);
		}
		List<ItemStack> pockets = inventory.getNonEquipmentItems();
		for (int slot = 0; slot < pockets.size(); slot++) {
			ItemStack held = pockets.get(slot);
			ItemStack grown = TinyItem.isTiny(held) ? TinyItem.grow(held) : ItemStack.EMPTY;
			if (!grown.isEmpty() && grown.is(wanted) && Inventory.isUsableForCrafting(grown)
				&& (there.isEmpty() || ItemStack.isSameItemSameComponents(there, held))) {
				return slot;
			}
		}
		return -1;
	}
}
