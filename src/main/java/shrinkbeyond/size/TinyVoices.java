package shrinkbeyond.size;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

/** To anyone bigger, a tiny player is quiet and squeaky. To themselves and other tiny ones they sound like anyone. */
public final class TinyVoices {
	public static final float VOLUME = 0.35F;
	public static final float PITCH = 1.6F;

	private TinyVoices() {
	}

	/**
	 * Plays a sound a tiny player makes, each of those around getting it the way they would hear it.
	 *
	 * @param except who is left out, as their own game already played it
	 */
	public static void play(ServerLevel level, Entity maker, @Nullable Entity except, SoundEvent sound, SoundSource source, float volume, float pitch) {
		Holder<SoundEvent> holder = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound);
		double range = sound.getRange(volume);
		long seed = level.random.nextLong();
		for (ServerPlayer listener : level.players()) {
			if (listener == except || listener.distanceToSqr(maker) >= range * range) {
				continue;
			}
			boolean small = listener != maker && !TinySize.isTiny(listener);
			listener.connection.send(new ClientboundSoundPacket(
				holder, source, maker.getX(), maker.getY(), maker.getZ(),
				small ? volume * VOLUME : volume, small ? Math.min(2.0F, pitch * PITCH) : pitch, seed
			));
		}
	}
}
