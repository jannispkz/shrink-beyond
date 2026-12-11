package shrinkbeyond.giant;

import net.minecraft.world.phys.Vec3;

/**
 * Where the biggest two sizes hear from. Their ears are far above everything on the ground, further than most sounds
 * carry. So they listen from down by their feet, and what happens up along their body is heard there too.
 */
public final class GiantHearing {
	/** As high up as the ears of anyone normal. */
	private static final double EARS = 1.62;

	private GiantHearing() {
	}

	public static Vec3 ears(Vec3 feet) {
		return feet.add(0.0, EARS, 0.0);
	}

	/**
	 * Where a sound is played so that it is heard right from those ears.
	 *
	 * @param eyes how high the giant's real eyes are
	 */
	public static Vec3 heardAt(Vec3 sound, Vec3 ears, double eyes) {
		// Above their head it is as far up from the ears as it is from the head.
		return sound.y <= ears.y ? sound : new Vec3(sound.x, ears.y + Math.max(0.0, sound.y - eyes), sound.z);
	}
}
