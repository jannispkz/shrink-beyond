package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyItem;

@Mixin(HumanoidArmorLayer.class)
abstract class HumanoidArmorLayerMixin {
	/** Tiny armour looks like normal armour on someone tiny. */
	@Redirect(
		method = "renderArmorPiece",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/world/item/ItemStack;")
	)
	private ItemStack shrinkbeyond$showTinyArmour(LivingEntity wearer, EquipmentSlot slot) {
		return TinyItem.grow(wearer.getItemBySlot(slot));
	}
}
