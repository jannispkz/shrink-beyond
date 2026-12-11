package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyItem;

@Mixin(PlayerRenderer.class)
abstract class TinyArmPoseMixin {
	/** Others see a loaded tiny crossbow held up like any other. */
	@Redirect(method = "getArmPose", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getItem()Lnet/minecraft/world/item/Item;"))
	private static Item shrinkbeyond$aimIt(ItemStack stack) {
		return TinyItem.grow(stack).getItem();
	}
}
