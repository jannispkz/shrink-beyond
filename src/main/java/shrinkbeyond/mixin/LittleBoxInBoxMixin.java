package shrinkbeyond.mixin;

import net.minecraft.world.inventory.ShulkerBoxSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.play.TinyItem;

/** A tiny shulker box does not go into a shulker box either, or boxes full of boxes would hold anything. */
@Mixin(ShulkerBoxSlot.class)
abstract class LittleBoxInBoxMixin {
	@Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$noTinyBox(ItemStack stack, CallbackInfoReturnable<Boolean> info) {
		if (Block.byItem(TinyItem.grow(stack).getItem()) instanceof ShulkerBoxBlock) {
			info.setReturnValue(false);
		}
	}
}
