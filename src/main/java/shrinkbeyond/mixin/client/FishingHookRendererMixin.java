package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.entity.FishingHookRenderer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyItem;

/** The line of a tiny rod starts at the hand that holds it. */
@Mixin(FishingHookRenderer.class)
abstract class FishingHookRendererMixin {
	@Redirect(method = "getHoldingArm", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getItem()Lnet/minecraft/world/item/Item;"))
	private static Item shrinkbeyond$holdTinyRod(ItemStack held, Player player) {
		return TinyItem.grow(held).getItem();
	}
}
