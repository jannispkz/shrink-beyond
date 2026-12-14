package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyItem;

@Mixin(HumanoidMobRenderer.class)
abstract class TinyGearLooksMixin {
	/** Tiny armour and wings look like the normal ones on someone tiny. */
	@Redirect(
		method = "getEquipmentIfRenderable",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/world/item/ItemStack;")
	)
	private static ItemStack shrinkbeyond$showTinyGear(LivingEntity wearer, EquipmentSlot slot) {
		return TinyItem.grow(wearer.getItemBySlot(slot));
	}
}
