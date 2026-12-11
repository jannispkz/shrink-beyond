package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyItem;

@Mixin(PlayerItemInHandLayer.class)
abstract class TinySpyglassArmMixin {
	/** And a tiny spyglass is put to the eye. */
	@Redirect(method = "renderArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z"))
	private boolean shrinkbeyond$toTheEye(ItemStack stack, Item item) {
		return TinyItem.grow(stack).is(item);
	}
}
