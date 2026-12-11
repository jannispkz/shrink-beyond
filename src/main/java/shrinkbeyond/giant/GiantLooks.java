package shrinkbeyond.giant;

import net.minecraft.world.entity.Entity;

/** The game shows names and shadows only as far as makes sense for someone normal. A giant is seen from further. */
public final class GiantLooks {
	private GiantLooks() {
	}

	/**
	 * How far away a giant counts as being, squared, for what the game only draws up close: a giant is that many times
	 * bigger, so it can be that many times further off. Anyone else is just as far as they are.
	 */
	public static double asIfCloser(double distanceSqr, Entity entity) {
		double scale = GiantSize.scaleOf(entity);
		return scale > 1.0 ? distanceSqr / (scale * scale) : distanceSqr;
	}
}
