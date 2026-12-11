package shrinkbeyond.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.CampfireSmokeParticle;
import net.minecraft.client.particle.FlameParticle;
import net.minecraft.client.particle.HugeExplosionParticle;
import net.minecraft.client.particle.LavaParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.SmokeParticle;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.pixel.LittleAmbience;
import shrinkbeyond.size.TinySize;

/** Keeps particles as small as whoever is looking at them, so a bit of dust does not fill a tiny player's screen. */
public final class TinyParticles {
	/** Particles are this close to the player who made them, measured in the height of that player. */
	private static final double OWN_PARTICLES = 2.5;

	private static double lastScale = 1.0;

	private TinyParticles() {
	}

	/** Added to every particle by a mixin. */
	public interface Resizable {
		void shrinkbeyond$resize(float factor);

		Vec3 shrinkbeyond$position();

		/** Puts it in a pixel and makes it that small, for good. */
		void shrinkbeyond$makeLittle(Vec3 spot);

		boolean shrinkbeyond$isLittle();
	}

	public static void onAdd(Particle particle) {
		// What a little flame gives off is little, whoever is looking.
		if (LittleAmbience.isLittle()) {
			Resizable little = (Resizable) particle;
			little.shrinkbeyond$makeLittle(LittleAmbience.place(little.shrinkbeyond$position()));
			return;
		}
		double scale = scaleFor(((Resizable) particle).shrinkbeyond$position());
		if (scale != 1.0) {
			resize(particle, scale);
		}
	}

	private static double scaleFor(Vec3 spot) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.level == null) {
			return 1.0;
		}
		double scale = TinySize.scaleOf(client.player);
		if (scale < 1.0) {
			return scale;
		}
		for (Player player : client.level.players()) {
			if (TinySize.isTiny(player) && player.position().distanceToSqr(spot) < Math.pow(player.getBbHeight() * OWN_PARTICLES, 2)) {
				return player.getScale();
			}
		}
		return 1.0;
	}

	/** While you shrink or grow, the particles already in the air change with you. */
	public static void tick(Minecraft client) {
		LocalPlayer player = client.player;
		double scale = player == null ? 1.0 : TinySize.scaleOf(player);
		if (player != null && scale != lastScale) {
			double factor = scale / lastScale;
			((AllParticles) client.particleEngine).shrinkbeyond$all().forEach(particle -> resize(particle, factor));
		}
		lastScale = scale;
	}

	/** Added to the particle engine by a mixin. */
	public interface AllParticles {
		Iterable<Particle> shrinkbeyond$all();
	}

	private static void resize(Particle particle, double factor) {
		if (!belongsToSomethingBig(particle) && !((Resizable) particle).shrinkbeyond$isLittle()) {
			((Resizable) particle).shrinkbeyond$resize((float) factor);
		}
	}

	/** A torch is still a huge torch, so its flame stays huge too. */
	private static boolean belongsToSomethingBig(Particle particle) {
		return particle instanceof FlameParticle
			|| particle instanceof SmokeParticle
			|| particle instanceof CampfireSmokeParticle
			|| particle instanceof LavaParticle
			|| particle instanceof HugeExplosionParticle;
	}
}
