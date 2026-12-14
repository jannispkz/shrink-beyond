package shrinkbeyond.mixin.client;

import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyItem;

/** Tiny bows and crossbows are held like the normal ones, with the other hand out of the way. */
@Mixin(FirstPersonHandsAndItems.class)
abstract class TinyInHandMixin {
	@Redirect(
		method = {"evaluateWhichHandsToRender", "isChargedCrossbow"},
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;is(Ljava/lang/Object;)Z")
	)
	private static boolean shrinkbeyond$chooseHands(ItemStack stack, Object item) {
		return TinyItem.grow(stack).getItem() == item;
	}
}
