package shrinkbeyond.giant;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The bigger you are, the more the world curves away from you, as if it were a ball. This only changes what is on
 * screen: the world itself stays flat. Positions are measured from a spot on the ground under the player, and the
 * curve is one divided by the radius of the ball. The shader does the same thing as this.
 */
public final class Bend {
	/** The radius of the ball the world looks like to the biggest giants, in blocks. */
	public static final double PLANET_RADIUS = 1200.0;
	private static final double RADIUS_WHEN_HUGE = 2000.0;
	/** The crosshair follows the curve in pieces this long. */
	public static final double PIECE = 4.0;
	/** How far past its body something can still be clicked, at the most. */
	private static final double MOST_PICK_RADIUS = 3.0;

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

	/** The same for someone in this world. The Nether and the End are no planets, and stay flat. */
	public static double curveFor(Level level, double scale) {
		return SkyBodies.hasSky(level) ? curveFor(scale) : 0.0;
	}

	/**
	 * Who is under the crosshair while the world is bent: the line from the eye curves the way the world does, and ends at
	 * the first block in the way.
	 *
	 * @param middle the spot on the ground the world curves away from
	 */
	@Nullable
	public static EntityHitResult pickEntity(Entity viewer, Vec3 eye, Vec3 view, double range, Vec3 middle, double curve) {
		Vec3 from = eye;
		for (double far = 0.0; far < range; far += PIECE) {
			// The eye itself does not move, only where the line goes from there.
			Vec3 to = unbend(eye.add(view.scale(Math.min(range, far + PIECE))).subtract(middle), curve).add(middle);
			BlockHitResult wall = viewer.level().clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, viewer));
			Vec3 end = wall.getType() == HitResult.Type.MISS ? to : wall.getLocation();
			EntityHitResult hit = ProjectileUtil.getEntityHitResult(viewer, from, end, new AABB(from, end).inflate(MOST_PICK_RADIUS),
				entity -> !entity.isSpectator() && entity.isPickable(), Double.MAX_VALUE);
			if (hit != null || wall.getType() != HitResult.Type.MISS) {
				return hit;
			}
			from = to;
		}
		return null;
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
