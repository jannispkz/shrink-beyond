package shrinkbeyond.mixin;

import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.play.TinyItem;

@Mixin(GrindstoneMenu.class)
abstract class GrindstoneMenuMixin {
	/** A tiny enchanted book with nothing left on it is a tiny book again. */
	@Inject(method = "removeNonCursesFrom", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$tinyBooksToo(ItemStack stack, CallbackInfoReturnable<ItemStack> info) {
		ItemStack result = info.getReturnValue();
		ItemStack normal = TinyItem.grow(result);
		if (TinyItem.isTiny(result) && normal.is(Items.ENCHANTED_BOOK) && !EnchantmentHelper.hasAnyEnchantments(normal)) {
			info.setReturnValue(TinyItem.shrink(normal.transmuteCopy(Items.BOOK)));
		}
	}
}
