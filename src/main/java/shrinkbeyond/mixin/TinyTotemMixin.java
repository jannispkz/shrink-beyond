package shrinkbeyond.mixin;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

@Mixin(LivingEntity.class)
abstract class TinyTotemMixin {
	/** A tiny totem saves a tiny life. It is too little for anyone big. */
	@Redirect(
		method = "checkTotemDeathProtection",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;get(Lnet/minecraft/core/component/DataComponentType;)Ljava/lang/Object;")
	)
	private Object shrinkbeyond$tinyTotem(ItemStack held, DataComponentType<?> protection) {
		return TinyItem.isTiny(held) && !TinySize.usesTinyThings((LivingEntity) (Object) this) ? null : held.get(protection);
	}

	/** It counts for the advancement as well. */
	@ModifyArg(method = "checkTotemDeathProtection", at = @At(value = "INVOKE", target = "Lnet/minecraft/advancements/triggers/UsedTotemTrigger;trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/ItemStack;)V"), index = 1)
	private ItemStack shrinkbeyond$countTotem(ItemStack used) {
		return TinyItem.grow(used);
	}
}
