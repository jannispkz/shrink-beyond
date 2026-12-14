package shrinkbeyond.mixin;

import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.crafting.CraftingInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyCrafting;

@Mixin(targets = "net.minecraft.world.inventory.AbstractCraftingMenu$1")
abstract class CraftingMenusMixin {
	/** Lets the recipe book add more of the same tiny items. */
	@Redirect(
		method = "recipeMatches",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/CraftingContainer;asCraftInput()Lnet/minecraft/world/item/crafting/CraftingInput;")
	)
	private CraftingInput shrinkbeyond$matchTinyItems(CraftingContainer grid) {
		return TinyCrafting.grow(grid.asCraftInput());
	}
}
