package shrinkbeyond.mixin;

import net.minecraft.world.inventory.CrafterMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyCrafting;
import shrinkbeyond.play.TinyItem;

/** The crafter's screen shows the tiny thing it is going to make. */
@Mixin(CrafterMenu.class)
abstract class AcrossCrafterMenuMixin {
	@Shadow
	@Final
	private CraftingContainer container;

	@Redirect(
		method = "refreshRecipeResult",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/CraftingContainer;asCraftInput()Lnet/minecraft/world/item/crafting/CraftingInput;")
	)
	private CraftingInput shrinkbeyond$findRecipesForTinyItems(CraftingContainer grid) {
		return TinyCrafting.grow(grid.asCraftInput());
	}

	@ModifyArg(
		method = "refreshRecipeResult",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/ResultContainer;setItem(ILnet/minecraft/world/item/ItemStack;)V"),
		index = 1
	)
	private ItemStack shrinkbeyond$showTinyThings(ItemStack made) {
		return TinyCrafting.isTiny(this.container.getItems()) ? TinyItem.shrink(made) : made;
	}
}
