package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.KineticWeapon;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.Spears;

/** A charge with a spear is as fast as it is for the one charging, or nobody tiny would ever be fast enough. */
@Mixin(KineticWeapon.class)
abstract class SpearChargeMixin {
	@Redirect(
		method = "damageEntities",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/component/KineticWeapon;getMotion(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/phys/Vec3;")
	)
	private Vec3 shrinkbeyond$asFastAsItFeels(Entity moving, ItemStack spear, int left, LivingEntity holder, EquipmentSlot slot) {
		return KineticWeapon.getMotion(moving).scale(1.0 / Spears.pace(holder));
	}

	@Redirect(
		method = "damageEntities",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;stabAttack(Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/entity/Entity;FZZZ)Z")
	)
	private boolean shrinkbeyond$hitAsHardAsTheyAreBig(
		LivingEntity holder, EquipmentSlot slot, Entity target, float damage, boolean hurts, boolean knocks, boolean dismounts
	) {
		return holder.stabAttack(slot, target, (float) (damage * Spears.weight(holder)), hurts, knocks, dismounts);
	}
}
