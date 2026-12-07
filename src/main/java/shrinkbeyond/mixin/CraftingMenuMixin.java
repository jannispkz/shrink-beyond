package shrinkbeyond.mixin;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyCrafting;
import shrinkbeyond.play.TinyItem;

@Mixin(CraftingMenu.class)
abstract class CraftingMenuMixin {
	@Redirect(
		method = "slotChangedCraftingGrid",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/CraftingContainer;asCraftInput()Lnet/minecraft/world/item/crafting/CraftingInput;")
	)
	private static CraftingInput shrinkbeyond$findRecipesForTinyItems(CraftingContainer grid) {
		return TinyCrafting.grow(grid.asCraftInput());
	}

	@Redirect(
		method = "slotChangedCraftingGrid",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/crafting/CraftingRecipe;assemble(Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;")
	)
	private static ItemStack shrinkbeyond$makeTinyThings(
		CraftingRecipe recipe, RecipeInput input, HolderLookup.Provider registries,
		AbstractContainerMenu menu, Level level, Player player, CraftingContainer grid, ResultContainer result, RecipeHolder<CraftingRecipe> last
	) {
		ItemStack made = recipe.assemble((CraftingInput) input, registries);
		return TinyCrafting.isTiny(grid.getItems()) ? TinyItem.shrink(made) : made;
	}
}
