package shrinkbeyond.mixin;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.giant.Company;

/** A totem that saves a giant saves them like anyone else. */
@Mixin(LivingEntity.class)
abstract class GiantTotemMixin {
	@Inject(method = "checkTotemDeathProtection", at = @At("HEAD"))
	private void shrinkbeyond$wholeTotem(DamageSource source, CallbackInfoReturnable<Boolean> info) {
		Company.giveInFull((LivingEntity) (Object) this, true);
	}

	@Inject(method = "checkTotemDeathProtection", at = @At("RETURN"))
	private void shrinkbeyond$totemDone(DamageSource source, CallbackInfoReturnable<Boolean> info) {
		Company.giveInFull((LivingEntity) (Object) this, false);
	}
}
