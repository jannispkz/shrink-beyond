package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.item.properties.conditional.IsUsingItem;
import net.minecraft.client.renderer.item.properties.numeric.UseCycle;
import net.minecraft.client.renderer.item.properties.numeric.UseDuration;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.client.TinyItemLook;

/** A tiny shield is raised, a tiny bow drawn and a tiny brush moved like a normal one. */
@Mixin({IsUsingItem.class, UseCycle.class, UseDuration.class})
abstract class HeldItemLookMixin {
	@Redirect(method = "get", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getUseItem()Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack shrinkbeyond$useTiny(LivingEntity holder) {
		return TinyItemLook.held(holder.getUseItem());
	}
}
