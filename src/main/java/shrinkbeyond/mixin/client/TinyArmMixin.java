package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import shrinkbeyond.play.TinyItem;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class TinyArmMixin {
	/** A tiny crossbow is wound up and a tiny shield is raised like the normal ones. */
	@ModifyVariable(method = "submitArmWithItem", at = @At("HEAD"), argsOnly = true)
	private ItemStack shrinkbeyond$holdNormal(ItemStack held) {
		return TinyItem.grow(held);
	}
}
