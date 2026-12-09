package shrinkbeyond.mixin;

import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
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
		if (TinyItem.areDifferent(left, right) && !left.getItem().isValidRepairItem(left, right)) {
			menu.getSlot(2).set(ItemStack.EMPTY);
			menu.setMaximumCost(0);
		}
	}
}
