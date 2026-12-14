package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.giant.GiantSize;

/** Healing and harming happen at once, so they have no time to cut short. A giant just gets less of them. */
@Mixin(targets = "net.minecraft.world.effect.HealOrHarmMobEffect")
abstract class GiantHealthMixin {
	@Redirect(
		method = {"applyEffectTick", "applyInstantaneousEffect"},
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;heal(F)V")
	)
	private void shrinkbeyond$healALittle(LivingEntity target, float amount) {
		target.heal((float) (amount / GiantSize.scaleOf(target)));
	}

	@Redirect(
		method = {"applyEffectTick", "applyInstantaneousEffect"},
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z")
	)
	private boolean shrinkbeyond$harmALittle(LivingEntity target, ServerLevel level, DamageSource source, float amount) {
		return target.hurtServer(level, source, (float) (amount / GiantSize.scaleOf(target)));
	}
}
