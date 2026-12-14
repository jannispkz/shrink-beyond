package shrinkbeyond;

import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** Small things the game has no words of its own for. */
public final class Sounds {
	private static final SoundEvent NOTHING = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("intentionally_empty"));

	private Sounds() {
	}

	/** Only this player hears it. */
	public static void tell(ServerPlayer player, SoundEvent sound, SoundSource source, float volume, float pitch) {
		player.connection.send(new ClientboundSoundPacket(
			BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), source, player.getX(), player.getY(), player.getZ(), volume, pitch, player.getRandom().nextLong()
		));
	}

	/** One of the sounds a block makes, which some have none of. */
	public static SoundEvent of(Optional<Holder<SoundEvent>> sound) {
		return sound.map(Holder::value).orElse(NOTHING);
	}
}
