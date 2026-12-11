package shrinkbeyond.mixin;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.play.TinyItem;

@Mixin(StonecutterMenu.class)
abstract class StonecutterMenuMixin {
	@Shadow
	private ItemStack input;

	@Shadow
	@Final
	Slot inputSlot;

	/** Every tiny thing is the same item, so the list of cuts would stay when one is swapped for another. */
	@Inject(method = "slotsChanged", at = @At("HEAD"))
	private void shrinkbeyond$anotherTinyThing(Container container, CallbackInfo info) {
		if (TinyItem.areDifferent(this.inputSlot.getItem(), this.input)) {
			this.input = ItemStack.EMPTY;
		}
	}
}
