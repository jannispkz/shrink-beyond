package shrinkbeyond.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyGear;

@Mixin(LivingEntity.class)
abstract class TinyWornHeadMixin {
	/** A tiny mob head fools that mob when someone tiny wears it, like a normal one on anyone else. */
	@Redirect(method = "getVisibilityPercent", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z"))
	private boolean shrinkbeyond$tinyHead(ItemStack worn, Item head) {
		return TinyGear.counts(worn, head, (LivingEntity) (Object) this);
	}
}
