package shrinkbeyond.mixin.client;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyItem;

@Mixin(AbstractClientPlayer.class)
abstract class TinyDrawFovMixin {
	/** Drawing a tiny bow pulls the view in as well. */
	@Redirect(method = "getFieldOfViewModifier", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z"))
	private boolean shrinkbeyond$drawIn(ItemStack stack, Item item) {
		return TinyItem.grow(stack).is(item);
	}
}
