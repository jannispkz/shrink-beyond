package shrinkbeyond.mixin;

import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.giant.SkyItem;

/** Nor does a hopper swallow them when they lie on it. */
@Mixin(HopperBlockEntity.class)
abstract class SkyHopperMixin {
	@Inject(method = "addItem(Lnet/minecraft/world/Container;Lnet/minecraft/world/entity/item/ItemEntity;)Z", at = @At("HEAD"), cancellable = true)
	private static void shrinkbeyond$tooMuchForAHopper(Container into, ItemEntity item, CallbackInfoReturnable<Boolean> info) {
		if (item.getItem().getItem() instanceof SkyItem) {
			info.setReturnValue(false);
		}
	}
}
