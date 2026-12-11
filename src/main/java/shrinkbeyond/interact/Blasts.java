package shrinkbeyond.interact;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.size.TinySize;

/**
 * Explosions, wind charges and the pull of a fishing rod come with the force for someone big, which sends a tiny player
 * across the map. They are still thrown well, but no further than a piston throws them.
 */
public final class Blasts {
	private Blasts() {
	}

	/**
	 * What someone goes at after a blast that would have left them going this fast. Several at once do not add up to
	 * more than a piston either, and nobody is slowed down who was faster than that already.
	 */
	public static Vec3 limit(Entity entity, Vec3 before, Vec3 after) {
		if (!TinySize.isTiny(entity)) {
			return after;
		}
		double most = Math.max(Bounces.FLING_ALONG, before.horizontalDistance());
		double along = after.horizontalDistance();
		double part = along > most ? most / along : 1.0;
		return new Vec3(after.x * part, Math.min(after.y, Math.max(Bounces.FLING_UP, before.y)), after.z * part);
	}
}
