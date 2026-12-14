package shrinkbeyond.mixin;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

@Mixin(Inventory.class)
abstract class InventoryMixin {
	@Shadow
	@Final
	public Player player;

	/** The recipe book shows tiny players what they can make out of tiny things. */
	@Redirect(method = "fillStackedContents", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/StackedItemContents;accountSimpleStack(Lnet/minecraft/world/item/ItemStack;)V"))
	private void shrinkbeyond$countTinyItems(StackedItemContents contents, ItemStack stack) {
		contents.accountSimpleStack(TinySize.usesTinyThings(this.player) ? TinyItem.grow(stack) : stack);
	}
}
