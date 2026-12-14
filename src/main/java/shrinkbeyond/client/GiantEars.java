package shrinkbeyond.client;

import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import shrinkbeyond.giant.GiantHearing;
import shrinkbeyond.giant.GiantSize;

/**
 * The game plays the sounds a player makes, like chewing, at their feet. The ears of a giant are too far up from there to
 * hear any of it. So a giant hears what they do themselves right where they listen. The biggest two sizes listen from
 * down by their feet, see {@link GiantHearing}.
 */
final class GiantEars {
	/** How far from the middle of the giant a sound still counts as their own. Anything else down there is too far to hear. */
	private static final double OWN = 0.3;

	private GiantEars() {
	}

	static void register() {
		PlaySoundEvent.BUS.addListener(event -> {
			SoundInstance sound = event.getSound();
			Minecraft client = Minecraft.getInstance();
			Entity giant = client.getCameraEntity();
			if (sound == null || giant == null || !GiantSize.isGiant(giant) || sound instanceof TickableSoundInstance
				|| sound.isRelative() || sound.getAttenuation() == SoundInstance.Attenuation.NONE) {
				return;
			}
			if (GiantSize.isHuge(giant)) {
				// A jukebox is told to stop by the very sound it started, so its music is left as it is.
				if (sound.getSource() != SoundSource.RECORDS) {
					Vec3 spot = new Vec3(sound.getX(), sound.getY(), sound.getZ());
					Vec3 heard = GiantHearing.heardAt(spot, GiantHearing.ears(giant.position()), giant.getEyeY());
					if (!heard.equals(spot)) {
						event.setSound(new Heard(sound, heard));
					}
				}
				return;
			}
			if (!isOfPlayers(sound)) {
				return;
			}
			double x = sound.getX() - giant.getX();
			double z = sound.getZ() - giant.getZ();
			boolean own = x * x + z * z <= OWN * OWN && sound.getY() >= giant.getY() - OWN && sound.getY() <= giant.getEyeY() + OWN;
			if (own) {
				// Water is heard from where its surface is. A giant wading through a pond is far too high up for that.
				event.setSound(new Heard(sound, isOfWater(sound)
					? surface(giant, sound)
					: client.gameRenderer.mainCamera().position()));
			}
		});
	}

	/**
	 * The kind of sound a player makes. A zombie at their ankles makes another kind. The one gulp at the end of a meal is
	 * the exception.
	 */
	private static boolean isOfPlayers(SoundInstance sound) {
		return sound.getSource() == SoundSource.PLAYERS || sound.getIdentifier().equals(SoundEvents.GENERIC_EAT.value().location());
	}

	private static boolean isOfWater(SoundInstance sound) {
		String name = sound.getIdentifier().getPath();
		return name.contains("splash") || name.contains(".swim");
	}

	private static Vec3 surface(Entity giant, SoundInstance sound) {
		BlockPos.MutableBlockPos at = BlockPos.containing(sound.getX(), sound.getY(), sound.getZ()).mutable();
		while (at.getY() < giant.getEyeY() && giant.level().getFluidState(at).is(FluidTags.WATER)) {
			at.move(Direction.UP);
		}
		return new Vec3(sound.getX(), Math.max(sound.getY(), at.getY()), sound.getZ());
	}

	/** The same sound, at another spot. */
	private record Heard(SoundInstance sound, Vec3 at) implements SoundInstance {
		@Override
		public Identifier getIdentifier() {
			return this.sound.getIdentifier();
		}

		@Override
		public boolean resolveAndSelectSound(SoundManager manager) {
			return this.sound.resolveAndSelectSound(manager);
		}

		@Override
		public WeighedSoundEvents getSoundEvent() {
			return this.sound.getSoundEvent();
		}

		@Override
		public Sound getSound() {
			return this.sound.getSound();
		}

		@Override
		public SoundSource getSource() {
			return this.sound.getSource();
		}

		@Override
		public boolean isLooping() {
			return this.sound.isLooping();
		}

		@Override
		public boolean isRelative() {
			return this.sound.isRelative();
		}

		@Override
		public int getDelay() {
			return this.sound.getDelay();
		}

		@Override
		public float getVolume() {
			return this.sound.getVolume();
		}

		@Override
		public float getPitch() {
			return this.sound.getPitch();
		}

		@Override
		public double getX() {
			return this.at.x;
		}

		@Override
		public double getY() {
			return this.at.y;
		}

		@Override
		public double getZ() {
			return this.at.z;
		}

		@Override
		public Attenuation getAttenuation() {
			return this.sound.getAttenuation();
		}

		@Override
		public boolean canStartSilent() {
			return this.sound.canStartSilent();
		}

		@Override
		public boolean canPlaySound() {
			return this.sound.canPlaySound();
		}

		@Override
		public CompletableFuture<AudioStream> getStream(SoundBufferLibrary buffers, Sound sound, boolean looping) {
			return this.sound.getStream(buffers, sound, looping);
		}
	}
}
