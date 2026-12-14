package shrinkbeyond.mixin;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SelectableRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.play.LittleStonecutter;
import shrinkbeyond.play.TinyItem;

@Mixin(StonecutterMenu.class)
abstract class StonecutterMenuMixin {
	@Shadow
	private ItemStack input;

	@Shadow
	@Final
	Slot inputSlot;

	@Shadow
	private SelectableRecipe.SingleInputSet<StonecutterRecipe> recipesForInput;

	/**
	 * Every tiny thing is the same item, so the list of cuts would stay when one is swapped for another. And what a
	 * little stonecutter cuts to tiny ones goes by the very thing, its wear and what it holds included.
	 */
	@Inject(method = "slotsChanged", at = @At("HEAD"))
	private void shrinkbeyond$anotherTinyThing(Container container, CallbackInfo info) {
		ItemStack now = this.inputSlot.getItem();
		if (TinyItem.areDifferent(now, this.input)
			|| (Object) this instanceof LittleStonecutter && !now.isEmpty() && !ItemStack.isSameItemSameComponents(now, this.input)) {
			this.input = ItemStack.EMPTY;
		}
	}

	@Inject(method = "setupRecipeList", at = @At("TAIL"))
	private void shrinkbeyond$cutToTiny(ItemStack stack, CallbackInfo info) {
		if ((Object) this instanceof LittleStonecutter && LittleStonecutter.canCut(stack)) {
			List<SelectableRecipe.SingleInputEntry<StonecutterRecipe>> cuts = new ArrayList<>(this.recipesForInput.entries());
			cuts.addFirst(LittleStonecutter.recipeFor(stack));
			this.recipesForInput = new SelectableRecipe.SingleInputSet<>(cuts);
		}
	}
}
