package shrinkbeyond.mixin;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

@Mixin(LivingEntity.class)
abstract class TinyWornHeadMixin {
	/** A tiny mob head fools that mob when someone tiny wears it, like a normal one on anyone else. */
	@Redirect(method = "getVisibilityPercent", at = @At(
		value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;get(Lnet/minecraft/core/component/DataComponentType;)Ljava/lang/Object;", ordinal = 0
	))
	private Object shrinkbeyond$tinyHead(ItemStack worn, DataComponentType<?> visibility) {
		return TinyItem.isTiny(worn) && !TinySize.usesTinyThings((LivingEntity) (Object) this) ? null : worn.get(visibility);
	}
}
