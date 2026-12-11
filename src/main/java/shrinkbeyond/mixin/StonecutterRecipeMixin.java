package shrinkbeyond.mixin;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyItem;

@Mixin(StonecutterRecipe.class)
abstract class StonecutterRecipeMixin {
	/** Tiny stone is cut the way normal stone is. */
	@Redirect(
		method = "matches(Lnet/minecraft/world/item/crafting/SingleRecipeInput;Lnet/minecraft/world/level/Level;)Z",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/crafting/Ingredient;test(Lnet/minecraft/world/item/ItemStack;)Z")
	)
	private boolean shrinkbeyond$cutTinyThings(Ingredient ingredient, ItemStack stack) {
		return ingredient.test(TinyItem.grow(stack));
	}
}
