package shrinkbeyond.mixin;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.little.LittleThrown;
import shrinkbeyond.size.TinySize;

/** What a tiny lingering potion leaves behind does little to someone big. Only a tiny one leaves a cloud under half a block. */
@Mixin(AreaEffectCloud.class)
abstract class TinyCloudMixin {
	@Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/effect/MobEffect;applyInstantenousEffect("
		+ "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/LivingEntity;ID)V"))
	private void shrinkbeyond$aTasteOfIt(MobEffect effect, Entity cloud, Entity owner, LivingEntity target, int amplifier, double strength) {
		effect.applyInstantenousEffect(cloud, owner, target, amplifier, this.shrinkbeyond$isSmallFor(target) ? LittleThrown.WEAK : strength);
	}

	@Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;addEffect("
		+ "Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z"))
	private boolean shrinkbeyond$notForLong(LivingEntity target, MobEffectInstance effect, Entity cloud) {
		if (this.shrinkbeyond$isSmallFor(target)) {
			effect = new MobEffectInstance(effect.getEffect(), effect.mapDuration(ticks -> (int) (ticks * LittleThrown.WEAK)),
				effect.getAmplifier(), effect.isAmbient(), effect.isVisible());
		}
		return target.addEffect(effect, cloud);
	}

	private boolean shrinkbeyond$isSmallFor(LivingEntity target) {
		return ((AreaEffectCloud) (Object) this).getRadius() < 0.5F && !TinySize.fitsInTinyPlaces(target);
	}
}
