package shrinkbeyond.mixin;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.play.TinyItem;

@Mixin(EnchantmentHelper.class)
abstract class EnchantmentHelperMixin {
	/** A tiny enchanted book stores its enchantments for later, like a big one, and is not enchanted itself. */
	@Inject(method = "getComponentType", at = @At("HEAD"), cancellable = true)
	private static void shrinkbeyond$tinyBooksStore(ItemStack stack, CallbackInfoReturnable<DataComponentType<ItemEnchantments>> info) {
		if (TinyItem.isTiny(stack) && TinyItem.grow(stack).is(Items.ENCHANTED_BOOK)) {
			info.setReturnValue(DataComponents.STORED_ENCHANTMENTS);
		}
	}

	/** Unbreaking does less for armour than for tools, also when it is tiny. */
	@ModifyVariable(method = "processDurabilityChange", at = @At("HEAD"), argsOnly = true)
	private static ItemStack shrinkbeyond$tinyArmourIsArmour(ItemStack stack) {
		return TinyItem.grow(stack);
	}
}
