package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyItem;

@Mixin(CustomHeadLayer.class)
abstract class TinyHeadLayerMixin {
	/** Tiny pumpkins and mob heads look like the normal ones on someone tiny. */
	@Redirect(
		method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/world/item/ItemStack;")
	)
	private ItemStack shrinkbeyond$showTinyHead(LivingEntity wearer, EquipmentSlot slot) {
		return TinyItem.grow(wearer.getItemBySlot(slot));
	}
}
