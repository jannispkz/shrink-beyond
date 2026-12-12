package shrinkbeyond.mixin.client;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyItem;

@Mixin(AbstractClientPlayer.class)
abstract class TinyDrawFovMixin {
	/** Drawing a tiny bow pulls the view in as well. How the game then asks whether it is a bow is different with OptiFine. */
	@Redirect(
		method = "getFieldOfViewModifier",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/AbstractClientPlayer;getUseItem()Lnet/minecraft/world/item/ItemStack;"),
		require = 0
	)
	private ItemStack shrinkbeyond$drawIn(AbstractClientPlayer player) {
		return TinyItem.grow(player.getUseItem());
	}
}
