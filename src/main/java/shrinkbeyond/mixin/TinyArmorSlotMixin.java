package shrinkbeyond.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.play.TinyGear;
import shrinkbeyond.size.TinySize;

/** The armour slots of the inventory. */
@Mixin(targets = "net.minecraft.world.inventory.ArmorSlot")
abstract class TinyArmorSlotMixin {
	@Shadow
	@Final
	private LivingEntity owner;

	@Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$tooBigToWear(ItemStack stack, CallbackInfoReturnable<Boolean> info) {
		if (TinySize.usesTinyThings(this.owner) && TinyGear.isTooBigToWear(stack)) {
			info.setReturnValue(false);
		}
	}
}
