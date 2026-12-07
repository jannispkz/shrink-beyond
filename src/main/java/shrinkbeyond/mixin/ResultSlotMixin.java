package shrinkbeyond.mixin;

import net.minecraft.core.NonNullList;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyCrafting;
import shrinkbeyond.play.TinyItem;

@Mixin(ResultSlot.class)
abstract class ResultSlotMixin {
	/** What is left after crafting, such as the bucket of a tiny bucket of milk. */
	@Redirect(
		method = "onTake",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/crafting/RecipeManager;getRemainingItemsFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;)Lnet/minecraft/core/NonNullList;")
	)
	private NonNullList<ItemStack> shrinkbeyond$leaveTinyThings(RecipeManager recipes, RecipeType<CraftingRecipe> type, RecipeInput input, Level level) {
		NonNullList<ItemStack> left = recipes.getRemainingItemsFor(type, TinyCrafting.grow((CraftingInput) input), level);
		for (int i = 0; i < left.size(); i++) {
			if (TinyItem.isTiny(input.getItem(i))) {
				left.set(i, TinyItem.shrink(left.get(i)));
			}
		}
		return left;
	}
}
