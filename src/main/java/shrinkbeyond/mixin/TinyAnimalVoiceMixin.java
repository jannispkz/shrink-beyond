package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinyVoices;

@Mixin(LivingEntity.class)
abstract class TinyAnimalVoiceMixin {
	/** A tiny animal peeps quietly. */
	@Inject(method = "getSoundVolume", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$peepQuietly(CallbackInfoReturnable<Float> info) {
		if (TinyAnimals.is((Entity) (Object) this)) {
			info.setReturnValue(info.getReturnValue() * TinyVoices.VOLUME);
		}
	}
}
