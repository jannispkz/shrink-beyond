package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinyVoices;

@Mixin(Entity.class)
abstract class TinyCreatureVoiceMixin {
	/** Steps, calls and cries of something tiny are as quiet as it is, except to others that size. */
	@Inject(method = "playSound(Lnet/minecraft/sounds/SoundEvent;FF)V", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$soundTheirSize(SoundEvent sound, float volume, float pitch, CallbackInfo info) {
		Entity self = (Entity) (Object) this;
		if (self.level() instanceof ServerLevel level && TinyAnimals.is(self) && !self.isSilent()) {
			TinyVoices.creature(level, self, sound, volume, pitch);
			info.cancel();
		}
	}
}
