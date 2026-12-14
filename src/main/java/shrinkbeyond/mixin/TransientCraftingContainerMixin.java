package shrinkbeyond.mixin;

import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyItem;

@Mixin(TransientCraftingContainer.class)
abstract class TransientCraftingContainerMixin {
	@Redirect(method = "fillStackedContents", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/StackedItemContents;accountSimpleStack(Lnet/minecraft/world/item/ItemStack;)V"))
	private void shrinkbeyond$countTinyItems(StackedItemContents contents, ItemStack stack) {
		contents.accountSimpleStack(TinyItem.grow(stack));
	}
}
