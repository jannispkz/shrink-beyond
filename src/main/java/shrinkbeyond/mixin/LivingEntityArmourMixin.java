package shrinkbeyond.mixin;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.play.TinyItem;

@Mixin(LivingEntity.class)
abstract class LivingEntityArmourMixin {
	/** Tiny armour wears out like any other. The game only wears down things that are armour themselves. */
	@Inject(method = "doHurtEquipment", at = @At("HEAD"))
	private void shrinkbeyond$wearOut(DamageSource source, float damage, EquipmentSlot[] slots, CallbackInfo info) {
		if (damage <= 0.0F) {
			return;
		}
		LivingEntity self = (LivingEntity) (Object) this;
		for (EquipmentSlot slot : slots) {
			ItemStack worn = self.getItemBySlot(slot);
			if (TinyItem.isTiny(worn) && TinyItem.grow(worn).getItem() instanceof ArmorItem && worn.canBeHurtBy(source)) {
				worn.hurtAndBreak((int) Math.max(1.0F, damage / 4.0F), self, slot);
			}
		}
	}
}
