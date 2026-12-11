package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.size.TinyVoices;

@Mixin(Player.class)
abstract class TinyVoiceMixin {
	/** Steps, grunts of pain, chewing and splashes all come through here. */
	@Inject(method = "playSound(Lnet/minecraft/sounds/SoundEvent;FF)V", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$soundTheirSize(SoundEvent sound, float volume, float pitch, CallbackInfo info) {
		Player self = (Player) (Object) this;
		if ((TinySize.isTiny(self) || GiantSize.isGiant(self)) && self.level() instanceof ServerLevel level) {
			// The one who makes it hears it from their own game.
			TinyVoices.play(level, self, self, sound, self.getSoundSource(), volume, pitch);
			info.cancel();
		}
	}
}
