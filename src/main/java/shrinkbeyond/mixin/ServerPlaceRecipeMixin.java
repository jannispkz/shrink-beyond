package shrinkbeyond.mixin;

import net.minecraft.recipebook.ServerPlaceRecipe;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyFurnace;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

@Mixin(ServerPlaceRecipe.class)
abstract class ServerPlaceRecipeMixin {
	@Shadow
	protected RecipeBookMenu<?, ?> menu;

	/** The recipe book gives tiny players their tiny items first, and never puts both sizes on one pile. */
	@Redirect(method = "moveItemToGrid", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;findSlotMatchingUnusedItem(Lnet/minecraft/world/item/ItemStack;)I"))
	private int shrinkbeyond$useTinyItems(Inventory inventory, ItemStack wanted, Slot slot, ItemStack item, int amount) {
		if (this.menu instanceof TinyFurnace.Little) {
			return inventory.findSlotMatchingUnusedItem(TinyItem.shrink(wanted));
		}
		if (!TinySize.isTiny(inventory.player) || this.menu instanceof AbstractFurnaceMenu) {
			return inventory.findSlotMatchingUnusedItem(wanted);
		}
		if (slot.hasItem()) {
			return inventory.findSlotMatchingUnusedItem(TinyItem.isTiny(slot.getItem()) ? TinyItem.shrink(wanted) : wanted);
		}
		int tiny = inventory.findSlotMatchingUnusedItem(TinyItem.shrink(wanted));
		return tiny != -1 ? tiny : inventory.findSlotMatchingUnusedItem(wanted);
	}
}
