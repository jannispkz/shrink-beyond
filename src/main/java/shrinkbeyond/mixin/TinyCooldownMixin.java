package shrinkbeyond.mixin;

import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import shrinkbeyond.play.TinyItem;

/** Every tiny thing is the same item, so it waits along with the normal one it is like, and not with all of them. */
@Mixin(ItemCooldowns.class)
abstract class TinyCooldownMixin {
	@ModifyVariable(method = "getCooldownGroup", at = @At("HEAD"), argsOnly = true)
	private ItemStack shrinkbeyond$waitLikeTheNormalOne(ItemStack stack) {
		return TinyItem.grow(stack);
	}
}
