package shrinkbeyond.mixin;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SingleItemRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.play.TinyItem;

@Mixin(SingleItemRecipe.class)
abstract class SingleItemRecipeMixin {
	/** What is cut from something tiny is tiny. */
	@Inject(
		method = "assemble(Lnet/minecraft/world/item/crafting/SingleRecipeInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;",
		at = @At("RETURN"),
		cancellable = true
	)
	private void shrinkbeyond$tinyFromTiny(SingleRecipeInput input, HolderLookup.Provider registries, CallbackInfoReturnable<ItemStack> info) {
		if (TinyItem.isTiny(input.item())) {
			info.setReturnValue(TinyItem.shrink(info.getReturnValue()));
		}
	}
}
