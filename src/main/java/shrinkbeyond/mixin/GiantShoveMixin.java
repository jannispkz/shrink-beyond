package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Ravager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.giant.GiantSize;

/** A ravager's roar and the dragon's wings shove whoever is there, however heavy they are. */
@Mixin({Ravager.class, EnderDragon.class})
abstract class GiantShoveMixin {
	@Redirect(method = {"strongKnockback", "knockBack"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;push(DDD)V"))
	private void shrinkbeyond$standFirm(Entity shoved, double x, double y, double z) {
		LivingEntity shover = (LivingEntity) (Object) this;
		double left = GiantSize.shoveLeft(shoved, shover.damageSources().mobAttack(shover));
		shoved.push(x * left, y * left, z * left);
	}
}
