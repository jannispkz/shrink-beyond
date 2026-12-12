package shrinkbeyond.mixin;

import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.play.TinyItem;

/** The same for hoppers, which do not ask the slot. */
@Mixin(ShulkerBoxBlockEntity.class)
abstract class LittleBoxInBoxEntityMixin {
	@Inject(method = "canPlaceItemThroughFace", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$noTinyBox(int slot, ItemStack stack, Direction side, CallbackInfoReturnable<Boolean> info) {
		if (!TinyItem.fitsInItems(stack)) {
			info.setReturnValue(false);
		}
	}
}
