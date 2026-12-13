package shrinkbeyond.giant;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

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

	/**
	 * From where someone normal would see a thing as big as this giant does, for what the game no longer draws some way off.
	 * The biggest giants have their eyes further up than that, and would see nothing small around their own feet.
	 */
	public static Vec3 nearerEye(Vec3 eye, Vec3 thing, @Nullable Entity viewer) {
		double scale = viewer == null ? 1.0 : GiantSize.scaleOf(viewer);
		return scale > 1.0 ? thing.lerp(eye, 1.0 / scale) : eye;
	}
}
