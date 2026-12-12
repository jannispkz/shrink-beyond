package shrinkbeyond.mixin;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.play.TinyItem;

/** Nor into a bundle, which does go into a box. */
@Mixin(BundleContents.Mutable.class)
abstract class LittleBoxInBundleMixin {
	@Inject(method = "tryInsert", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$noTinyBox(ItemStack stack, CallbackInfoReturnable<Integer> info) {
		if (!TinyItem.fitsInItems(stack)) {
			info.setReturnValue(0);
		}
	}

	/** This takes it out of its slot before it finds out that it does not fit. */
	@Inject(method = "tryTransfer", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$leaveTinyBox(Slot slot, Player player, CallbackInfoReturnable<Integer> info) {
		if (!TinyItem.fitsInItems(slot.getItem())) {
			info.setReturnValue(0);
		}
	}
}
