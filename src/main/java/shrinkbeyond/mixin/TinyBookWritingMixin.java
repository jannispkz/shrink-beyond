package shrinkbeyond.mixin;

import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyItem;

/** Writing in a tiny book and quill, and signing it. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class TinyBookWritingMixin {
	@Redirect(
		method = {"updateBookContents", "signBook"},
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z")
	)
	private boolean shrinkbeyond$writeInTinyBooks(ItemStack book, Item writable) {
		return TinyItem.grow(book).is(writable);
	}

	/** A signed tiny book is still tiny. */
	@Redirect(method = "signBook", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;transmuteCopy(Lnet/minecraft/world/level/ItemLike;)Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack shrinkbeyond$signTinyBooks(ItemStack book, ItemLike signed) {
		ItemStack made = TinyItem.grow(book).transmuteCopy(signed);
		return TinyItem.isTiny(book) ? TinyItem.shrink(made) : made;
	}
}
