package shrinkbeyond.mixin;

import net.minecraft.core.NonNullList;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyCrafting;
import shrinkbeyond.play.TinyItem;

@Mixin(ResultSlot.class)
abstract class ResultSlotMixin {
	@Shadow
	private NonNullList<ItemStack> getRemainingItems(CraftingInput input, Level level) {
		throw new AssertionError();
	}

	/** What is left after crafting, such as the bucket of a tiny bucket of milk. */
	@Redirect(
		method = "onTake",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/ResultSlot;getRemainingItems(Lnet/minecraft/world/item/crafting/CraftingInput;Lnet/minecraft/world/level/Level;)Lnet/minecraft/core/NonNullList;")
	)
	private NonNullList<ItemStack> shrinkbeyond$leaveTinyThings(ResultSlot slot, CraftingInput input, Level level) {
		CraftingInput grown = TinyCrafting.grow(input);
		NonNullList<ItemStack> left = this.getRemainingItems(grown, level);
		if (grown == input) {
			return left;
		}
		for (int i = 0; i < left.size(); i++) {
			if (TinyItem.isTiny(input.getItem(i))) {
				left.set(i, TinyItem.shrink(left.get(i)));
			}
		}
		return left;
	}
}
