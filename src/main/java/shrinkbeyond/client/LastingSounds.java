package shrinkbeyond.client;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.BiomeAmbientSoundsHandler;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundSource;
import shrinkbeyond.mixin.client.SoundEngineAccessor;
import shrinkbeyond.mixin.client.SoundManagerAccessor;

/**
 * Sounds that go on for as long as something lasts, like the hum of a small world or a bee. Whoever would end them stays
 * behind when the player changes worlds, so they would go on for ever.
 */
public final class LastingSounds {
	private LastingSounds() {
	}

	/** Called when the player leaves a world without the game going quiet. */
	public static void leave() {
		SoundManager sounds = Minecraft.getInstance().getSoundManager();
		SoundEngineAccessor engine = (SoundEngineAccessor) ((SoundManagerAccessor) sounds).shrinkbeyond$engine();
		for (SoundInstance sound : List.copyOf(engine.shrinkbeyond$playing().keySet())) {
			if (sound instanceof BiomeAmbientSoundsHandler.LoopSoundInstance hum) {
				hum.fadeOut();
			} else if (sound.isLooping() && sound.getSource() != SoundSource.MUSIC) {
				sounds.stop(sound);
			}
		}
	}
}
