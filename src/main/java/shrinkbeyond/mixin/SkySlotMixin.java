package shrinkbeyond.mixin;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.giant.SkyItem;

/** The sun and the moon go in nobody's chest: only in your own pockets. */
@Mixin(Slot.class)
abstract class SkySlotMixin {
	@Shadow
	@Final
	public Container container;

	@Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$notInThere(ItemStack stack, CallbackInfoReturnable<Boolean> info) {
		if (stack.getItem() instanceof SkyItem && !(this.container instanceof Inventory)) {
			info.setReturnValue(false);
		}
	}
}
