package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyItem;

/** Tiny bows, crossbows and maps are held like the normal ones. */
@Mixin(ItemInHandRenderer.class)
abstract class TinyInHandMixin {
	@Redirect(
		method = {"evaluateWhichHandsToRender", "selectionUsingItemWhileHoldingBowLike", "isChargedCrossbow"},
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z")
	)
	private static boolean shrinkbeyond$chooseHands(ItemStack stack, Item item) {
		return TinyItem.grow(stack).is(item);
	}

	@Redirect(method = "renderArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z"))
	private boolean shrinkbeyond$holdTheMap(ItemStack stack, Item item) {
		return TinyItem.grow(stack).is(item);
	}

	@Redirect(method = "renderArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getItem()Lnet/minecraft/world/item/Item;"))
	private Item shrinkbeyond$holdTheCrossbow(ItemStack stack) {
		return TinyItem.grow(stack).getItem();
	}
}
