package shrinkbeyond.mixin;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.play.TinyItem;

@Mixin(ItemStack.class)
abstract class TinyRepairMixin {
	@Inject(method = "isValidRepairItem", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$mendTinyWithTiny(ItemStack material, CallbackInfoReturnable<Boolean> info) {
		ItemStack self = (ItemStack) (Object) this;
		if (TinyItem.isTiny(self)) {
			info.setReturnValue(TinyItem.isMendedWith(self, material));
		}
	}
}
