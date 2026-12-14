package shrinkbeyond.mixin;

import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import shrinkbeyond.play.TinyItem;

@Mixin(ItemStack.class)
abstract class OldWorldsItemMixin {
	/** Tiny things from a world of an older version become like new ones, or they would not stack. */
	@ModifyArg(
		method = "<init>(Lnet/minecraft/core/Holder;ILnet/minecraft/core/component/DataComponentPatch;)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/core/component/PatchedDataComponentMap;fromPatch(Lnet/minecraft/core/component/DataComponentMap;Lnet/minecraft/core/component/DataComponentPatch;)Lnet/minecraft/core/component/PatchedDataComponentMap;"),
		index = 1
	)
	private static DataComponentPatch shrinkbeyond$renew(DataComponentPatch components) {
		return TinyItem.renewed(components);
	}
}
