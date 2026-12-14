package shrinkbeyond.mixin;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SelectableRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import shrinkbeyond.play.TinyItem;

/** The list a stonecutter picks from. */
@Mixin(SelectableRecipe.SingleInputSet.class)
abstract class StonecutterRecipeMixin {
	/** Tiny stone is cut the way normal stone is. */
	@ModifyVariable(method = {"acceptsInput", "selectByInput"}, at = @At("HEAD"), argsOnly = true)
	private ItemStack shrinkbeyond$cutTinyThings(ItemStack stack) {
		return TinyItem.grow(stack);
	}
}
