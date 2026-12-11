package shrinkbeyond.mixin.client;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyItem;

@Mixin(LocalPlayer.class)
abstract class TinyBookScreenMixin {
	/** A tiny book and quill opens the writing screen. */
	@Redirect(method = "openItemGui", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z"))
	private boolean shrinkbeyond$writeInTinyBooks(ItemStack book, Item writable) {
		return TinyItem.grow(book).is(writable);
	}
}
