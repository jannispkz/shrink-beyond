package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyItem;

@Mixin(ServerPlayer.class)
abstract class TinyBookMixin {
	/** A tiny written book opens like any other. Only a tiny player gets as far as this, see TinyHands. */
	@Redirect(method = "openItemGui", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z"))
	private boolean shrinkbeyond$openTinyBooks(ItemStack book, Item written) {
		return TinyItem.grow(book).is(written);
	}
}
