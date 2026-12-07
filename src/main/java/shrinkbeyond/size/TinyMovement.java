package shrinkbeyond.size;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public final class TinyMovement {
	private TinyMovement() {
	}

	/** How fast someone moves compared to normal. */
	public static double speed(Entity entity) {
		// In water the swim speed attribute already made them slower.
		boolean swimming = entity.isInWater() && !(entity instanceof Player player && player.getAbilities().flying);
		return swimming ? hurry(entity) : stride(entity);
	}

	/** How long someone's steps are compared to normal. */
	public static double stride(Entity entity) {
		return TinySize.scaleOf(entity) * hurry(entity);
	}

	/** Sprinting tiny players are a lot faster than their size, because a room is hundreds of steps wide to them. */
	private static double hurry(Entity entity) {
		return entity.isSprinting() ? 1.0 + (1.0 - TinySize.scaleOf(entity)) * 0.8 : 1.0;
	}
}
