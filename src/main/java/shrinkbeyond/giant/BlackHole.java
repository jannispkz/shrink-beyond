package shrinkbeyond.giant;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Whoever drifts long enough is found by a black hole. First there is only a light behind them. It pulls them in once
 * they turn around to look, or after a while if they never do, and that ends the same way as getting too small does.
 * It is always above them, away from the planet they left, so the way into it never goes through that.
 */
public final class BlackHole {
	/** How long someone drifts before the light shows up. */
	public static final int LIGHT_AFTER = 20 * 30;
	/** Whoever never turns around is pulled in this long after the light showed up. */
	public static final int PATIENCE = 20 * 15;
	/** Looking at it for this long is enough. */
	public static final int SEEN_FOR = 20;
	/** Being pulled in takes this long. */
	public static final int PULL_TICKS = 100;
	/** How many blocks away from the player it is. */
	public static final double FAR = 56.0;
	/** How high above them it is at least and at most, in degrees up from level. */
	private static final double LOWEST = 25.0;
	private static final double HIGHEST = 60.0;
	/** How close to the middle of their view it has to be, to count as looking at it. */
	private static final double SEEN_WITHIN = Math.cos(Math.toRadians(35.0));

	public enum Happens {
		NOTHING, LIGHT, PULL, SWALLOW
	}

	private final int since;
	/** Which way from the player it is. Null until the light shows up. */
	@Nullable
	private Vec3 way;
	private int litSince;
	private int seen;
	private int pulledSince = -1;

	public BlackHole(int now) {
		this.since = now;
	}

	/** One tick of drifting while looking this way, with the head turned this way. */
	public Happens tick(int now, Vec3 view, float yaw) {
		if (this.way == null) {
			if (now - this.since < LIGHT_AFTER) {
				return Happens.NOTHING;
			}
			this.way = behind(view, yaw);
			this.litSince = now;
			return Happens.LIGHT;
		}
		if (!this.isPulling()) {
			this.seen = view.dot(this.way) > SEEN_WITHIN ? this.seen + 1 : 0;
			if (this.seen < SEEN_FOR && now - this.litSince < PATIENCE) {
				return Happens.NOTHING;
			}
			this.pulledSince = now;
			return Happens.PULL;
		}
		// A moment longer than the pull takes, so that their game is done showing it.
		return now - this.pulledSince > PULL_TICKS + 5 ? Happens.SWALLOW : Happens.NOTHING;
	}

	/**
	 * Behind their back, where they do not see it until they turn around. Someone looking down at the planet has it
	 * higher up behind them than someone looking ahead or up.
	 */
	private static Vec3 behind(Vec3 view, float yaw) {
		double down = Math.toDegrees(Math.asin(Mth.clamp(-view.y, -1.0, 1.0)));
		double up = Math.toRadians(Mth.clamp(down, LOWEST, HIGHEST));
		Vec3 back = Vec3.directionFromRotation(0.0F, yaw).scale(-Math.cos(up));
		return new Vec3(back.x, Math.sin(up), back.z);
	}

	@Nullable
	public Vec3 way() {
		return this.way;
	}

	/** Once it pulls, there is no getting away. */
	public boolean isPulling() {
		return this.pulledSince >= 0;
	}
}
