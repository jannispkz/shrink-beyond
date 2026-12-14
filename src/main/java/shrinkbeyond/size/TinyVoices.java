package shrinkbeyond.size;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.PlayLevelSoundEvent;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.giant.GiantSize;

/**
 * To anyone bigger, a tiny player is quiet and squeaky, and so are the little things they use. To anyone smaller, a
 * giant is loud and deep. To themselves and others their size they sound like anyone.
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
	 * Plays the sound of a little thing, such as a little chest. Anyone tiny hears the normal one for something their size.
	 *
	 * @param except the player whose own game plays it when this is called there, and who is left out by the server
	 * @param volume how loud the normal one is
	 * @param pitch how high the normal one is
	 */
	public static void little(Level level, @Nullable Player except, Vec3 at, SoundEvent sound, SoundSource source, float volume, float pitch) {
		if (level instanceof ServerLevel server) {
			play(server, except, at, sound, source, volume, pitch, true);
		} else if (except != null) {
			boolean small = TinySize.usesTinyThings(except);
			level.playSound(except, at.x, at.y, at.z, sound, source, small ? volume : volume * VOLUME, small ? pitch : Math.min(2.0F, pitch * PITCH));
		}
	}

	/** Plays a sound an animal or a monster as small as a tiny player makes. Nobody bigger notices the monsters. */
	public static void creature(ServerLevel level, Entity maker, SoundEvent sound, float volume, float pitch) {
		play(level, null, maker.position(), sound, maker.getSoundSource(), volume, pitch, !(maker instanceof Enemy));
	}

	private static void play(
		ServerLevel level, @Nullable Player except, Vec3 at, SoundEvent sound, SoundSource source, float volume, float pitch, boolean reachesBig
	) {
		PlayLevelSoundEvent.AtPosition event = ForgeEventFactory.onPlaySoundAtPosition(
			level, at.x, at.y, at.z, BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), source, volume, pitch
		);
		if (event == null || event.getSound() == null) {
			return;
		}
		long seed = level.getRandom().nextLong();
		float high = Math.min(2.0F, pitch * PITCH);
		for (ServerPlayer listener : level.players()) {
			boolean small = TinySize.usesTinyThings(listener);
			double range = small ? rangeAmongTiny(sound, volume) : sound.getRange(volume * VOLUME);
			double away = Math.sqrt(listener.distanceToSqr(at));
			if (listener != except && away < range && (small || reachesBig)) {
				listener.connection.send(new ClientboundSoundPacket(
					event.getSound(), source, at.x, at.y, at.z, small ? fading(volume, away, range) : volume * VOLUME, small ? pitch : high, seed
				));
			}
		}
	}

	/**
	 * Plays a sound a tiny player or a giant makes, each of those around getting it the way they would hear it.
	 *
	 * @param except who is left out, as their own game already played it
	 */
	public static void play(ServerLevel level, Entity maker, @Nullable Entity except, SoundEvent sound, SoundSource source, float volume, float pitch) {
		Holder<SoundEvent> holder = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound);
		boolean tiny = TinySize.isTiny(maker);
		long seed = level.getRandom().nextLong();
		for (ServerPlayer listener : level.players()) {
			boolean small = tiny && listener != maker && !TinySize.isTiny(listener);
			boolean big = !tiny && listener != maker && GiantSize.scaleOf(listener) < GiantSize.scaleOf(maker) * 0.99;
			float loud = big ? volume * GIANT_VOLUME : volume;
			// Among themselves, tiny players hear each other as far as their size goes.
			boolean amongTiny = tiny && !small && listener != maker;
			double range = amongTiny ? rangeAmongTiny(sound, loud) : sound.getRange(loud);
			double away = Math.sqrt(listener.distanceToSqr(maker));
			if (listener == except || away >= range) {
				continue;
			}
			listener.connection.send(new ClientboundSoundPacket(
				holder, source, maker.getX(), maker.getY(), maker.getZ(),
				small ? volume * VOLUME : amongTiny ? fading(loud, away, range) : loud,
				small ? Math.min(2.0F, pitch * PITCH) : big ? Math.max(0.5F, pitch * GIANT_PITCH) : pitch, seed
			));
		}
	}

	/** How many blocks away someone tiny hears something their size: as many steps as it is for anyone of normal size. */
	private static double rangeAmongTiny(SoundEvent sound, float volume) {
		return sound.getRange(volume) * TinySize.TINY_SCALE;
	}

	/**
	 * The game itself fades every sound over 16 blocks, so over the short way it goes among tiny players that has to be
	 * done here.
	 */
	private static float fading(float volume, double away, double range) {
		return (float) (Math.min(1.0F, volume) * (1.0 - away / range));
	}
}
