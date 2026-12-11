package shrinkbeyond.mixin;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import shrinkbeyond.giant.Company;

/** Every potion, food and creature gives its effect through here. */
@Mixin(LivingEntity.class)
abstract class GiantDoseMixin {
	@ModifyVariable(
		method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
		at = @At("HEAD"),
		argsOnly = true
	)
	private MobEffectInstance shrinkbeyond$aSipForAGiant(MobEffectInstance effect) {
		return Company.dose((LivingEntity) (Object) this, effect);
	}
}
