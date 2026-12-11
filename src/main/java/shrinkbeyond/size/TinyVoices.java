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
import shrinkbeyond.giant.GiantSize;

/**
 * To anyone bigger, a tiny player is quiet and squeaky. To anyone smaller, a giant is loud and deep. To themselves and
 * others their size they sound like anyone.
 */
public final class TinyVoices {
	public static final float VOLUME = 0.35F;
	public static final float PITCH = 1.6F;
	/** A giant is the other way around. Louder than full also means it carries further. */
	public static final float GIANT_VOLUME = 1.0F / VOLUME;
	public static final float GIANT_PITCH = 1.0F / PITCH;

	private TinyVoices() {
	}

	/**
	 * Plays a sound a tiny player or a giant makes, each of those around getting it the way they would hear it.
	 *
	 * @param except who is left out, as their own game already played it
	 */
	public static void play(ServerLevel level, Entity maker, @Nullable Entity except, SoundEvent sound, SoundSource source, float volume, float pitch) {
		Holder<SoundEvent> holder = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound);
		boolean tiny = TinySize.isTiny(maker);
		long seed = level.random.nextLong();
		for (ServerPlayer listener : level.players()) {
			boolean small = tiny && listener != maker && !TinySize.isTiny(listener);
			boolean big = !tiny && listener != maker && GiantSize.scaleOf(listener) < GiantSize.scaleOf(maker) * 0.99;
			float loud = big ? volume * GIANT_VOLUME : volume;
			double range = sound.getRange(loud);
			if (listener == except || listener.distanceToSqr(maker) >= range * range) {
				continue;
			}
			listener.connection.send(new ClientboundSoundPacket(
				holder, source, maker.getX(), maker.getY(), maker.getZ(),
				small ? volume * VOLUME : loud,
				small ? Math.min(2.0F, pitch * PITCH) : big ? Math.max(0.5F, pitch * GIANT_PITCH) : pitch, seed
			));
		}
	}
}
