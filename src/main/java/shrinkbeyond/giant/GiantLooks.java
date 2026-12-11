package shrinkbeyond.giant;

import net.minecraft.world.entity.Entity;

/** The game sizes names and shadows for someone normal. These make them go with the size of a giant. */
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

	/** How big the letters of a giant's name are: as big as the giant, and even bigger for a bigger giant reading it. */
	public static double letters(double wearer, double reader) {
		return Math.max(wearer, reader);
	}
}
