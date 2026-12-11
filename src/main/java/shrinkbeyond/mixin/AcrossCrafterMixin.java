package shrinkbeyond.mixin;

import java.util.Optional;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CrafterBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyCrafting;
import shrinkbeyond.play.TinyItem;

/** A crafter treats tiny things the way a crafting table does. */
@Mixin(CrafterBlock.class)
abstract class AcrossCrafterMixin {
	@Redirect(
		method = "dispenseFrom",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/CrafterBlock;getPotentialResults(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/crafting/CraftingInput;)Ljava/util/Optional;")
	)
	private Optional<RecipeHolder<CraftingRecipe>> shrinkbeyond$findRecipesForTinyItems(Level level, CraftingInput input) {
		return CrafterBlock.getPotentialResults(level, TinyCrafting.grow(input));
	}

	@Redirect(
		method = "dispenseFrom",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/crafting/CraftingRecipe;assemble(Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;")
	)
	private ItemStack shrinkbeyond$makeTinyThings(CraftingRecipe recipe, RecipeInput input, HolderLookup.Provider registries) {
		CraftingInput grid = (CraftingInput) input;
		ItemStack made = recipe.assemble(TinyCrafting.grow(grid), registries);
		return TinyCrafting.isTiny(grid.items()) ? TinyItem.shrink(made) : made;
	}

	@Redirect(
		method = "dispenseFrom",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/crafting/CraftingRecipe;getRemainingItems(Lnet/minecraft/world/item/crafting/RecipeInput;)Lnet/minecraft/core/NonNullList;")
	)
	private NonNullList<ItemStack> shrinkbeyond$leaveTinyThings(CraftingRecipe recipe, RecipeInput input) {
		NonNullList<ItemStack> left = recipe.getRemainingItems(TinyCrafting.grow((CraftingInput) input));
		for (int i = 0; i < left.size(); i++) {
			if (TinyItem.isTiny(input.getItem(i))) {
				left.set(i, TinyItem.shrink(left.get(i)));
			}
		}
		return left;
	}
}
