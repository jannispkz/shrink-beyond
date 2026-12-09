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
		return swimming ? 1.0 : stride(entity);
	}

	/** How long someone's steps are compared to normal. */
	public static double stride(Entity entity) {
		return TinySize.scaleOf(entity);
	}
}
