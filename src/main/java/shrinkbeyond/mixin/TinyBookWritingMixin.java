package shrinkbeyond.mixin;

import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyItem;

/** Signing a tiny book and quill. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class TinyBookWritingMixin {

	/** A signed tiny book is still tiny. */
	@Redirect(method = "signBook", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;transmuteCopy(Lnet/minecraft/world/level/ItemLike;)Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack shrinkbeyond$signTinyBooks(ItemStack book, ItemLike signed) {
		ItemStack made = TinyItem.grow(book).transmuteCopy(signed);
		return TinyItem.isTiny(book) ? TinyItem.shrink(made) : made;
	}
}
