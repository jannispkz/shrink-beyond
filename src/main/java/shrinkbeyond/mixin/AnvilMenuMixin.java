package shrinkbeyond.mixin;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.play.TinyItem;

@Mixin(AnvilMenu.class)
abstract class AnvilMenuMixin {
	/** Every tiny thing is the same item, so the game would repair a tiny pickaxe with a tiny hoe. */
	@Inject(method = "createResult", at = @At("RETURN"))
	private void shrinkbeyond$onlyTheSame(CallbackInfo info) {
		AnvilMenu menu = (AnvilMenu) (Object) this;
		ItemStack left = menu.getSlot(0).getItem();
		ItemStack right = menu.getSlot(1).getItem();
		// An enchanted book goes on anything of its own size.
		boolean book = right.has(DataComponents.STORED_ENCHANTMENTS);
		if (book ? TinyItem.isTiny(left) != TinyItem.isTiny(right) : TinyItem.areDifferent(left, right) && !left.getItem().isValidRepairItem(left, right)) {
			menu.getSlot(2).set(ItemStack.EMPTY);
			menu.setMaximumCost(0);
		}
	}

	/** An enchantment that fits a tool fits the tiny one too. */
	@Redirect(method = "createResult", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/enchantment/Enchantment;canEnchant(Lnet/minecraft/world/item/ItemStack;)Z"))
	private boolean shrinkbeyond$fitsTinyThings(Enchantment enchantment, ItemStack stack) {
		ItemStack normal = TinyItem.grow(stack);
		return TinyItem.isTiny(stack) && normal.is(Items.ENCHANTED_BOOK) || enchantment.canEnchant(normal);
	}
}
