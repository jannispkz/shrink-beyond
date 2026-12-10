package shrinkbeyond.giant;

import net.minecraft.world.phys.Vec3;

/**
 * The bigger you are, the more the world curves away from you, as if it were a ball. This only changes what is on
 * screen: the world itself stays flat. Positions are measured from a spot on the ground under the player, and the
 * curve is one divided by the radius of the ball. The shader does the same thing as this.
 */
public final class Bend {
	/** The radius of the ball the world looks like to the biggest giants, in blocks. */
	public static final double PLANET_RADIUS = 1200.0;
	private static final double RADIUS_WHEN_HUGE = 2000.0;

	private Bend() {
	}

	/**
	 * Nothing at normal size, next to nothing at 4 times, and just noticeable at 16. At 64 times the horizon is clearly
	 * round. It lies further out than the land is loaded, and a picture of the land fills the rest.
	 */
	public static double curveFor(double scale) {
		double steps = Math.max(0.0, Math.log(scale) / Math.log(GiantSize.HUGE));
		if (steps <= 1.0) {
			return steps * steps / RADIUS_WHEN_HUGE;
		}
		double beyond = Math.min(1.0, (steps - 1.0) / (Math.log(GiantSize.COLOSSAL / GiantSize.HUGE) / Math.log(GiantSize.HUGE)));
		return 1.0 / (RADIUS_WHEN_HUGE + (PLANET_RADIUS - RADIUS_WHEN_HUGE) * beyond);
	}

	/** Where a flat spot shows up. */
	public static Vec3 bend(Vec3 spot, double curve) {
		if (curve <= 0.0) {
			return spot;
		}
		double angle = Math.min(Math.PI, spot.horizontalDistance() * curve);
		double stretch = (angle < 1.0E-4 ? 1.0 : Math.sin(angle) / angle) * (1.0 + spot.y * curve);
		double half = Math.sin(angle * 0.5);
		return new Vec3(spot.x * stretch, spot.y * Math.cos(angle) - 2.0 * half * half / curve, spot.z * stretch);
	}

	/** Which flat spot shows up there. */
	public static Vec3 unbend(Vec3 spot, double curve) {
		if (curve <= 0.0) {
			return spot;
		}
		double radius = 1.0 / curve;
		double up = spot.y + radius;
		double out = spot.horizontalDistance();
		double along = Math.atan2(out, up) * radius;
		double stretch = out < 1.0E-9 ? 1.0 : along / out;
		return new Vec3(spot.x * stretch, Math.sqrt(up * up + out * out) - radius, spot.z * stretch);
	}
}
