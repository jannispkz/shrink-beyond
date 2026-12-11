package shrinkbeyond.mixin.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.pixel.LittleAmbience;

/** Little flames are shown, but do not crackle as loudly as big ones. */
@Mixin(ClientLevel.class)
abstract class LittleFlameMixin {
	@Inject(method = "playLocalSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ)V", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$quiet(
		double x, double y, double z, SoundEvent sound, SoundSource source, float volume, float pitch, boolean far, CallbackInfo info
	) {
		if (LittleAmbience.isLittle()) {
			info.cancel();
		}
	}
}
