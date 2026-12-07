package shrinkbeyond.depth;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * One of the spongy balls in the world of atoms.
 *
 * @param hole whether you can climb inside from the top
 */
public record Ball(Vec3 centre, int radius, int colour, boolean hole, long seed) {
	public static final int SPACING = Scatter.CUBE;
	/** The world repeats after this many layers, so you can fall forever. */
	static final int LAYERS = 4;

	@Nullable
	public static Ball at(int cubeX, int cubeY, int cubeZ) {
		RandomSource random = Scatter.random(cubeX, Math.floorMod(cubeY, LAYERS), cubeZ, 11);
		if (random.nextFloat() > 0.8F) {
			return null;
		}
		int radius = 5 + random.nextInt(7);
		Vec3 centre = Scatter.centre(cubeX, cubeY, cubeZ, radius, random);
		Vec3 snapped = new Vec3(Mth.floor(centre.x) + 0.5, Mth.floor(centre.y) + 0.5, Mth.floor(centre.z) + 0.5);
		return new Ball(snapped, radius, random.nextInt(3), radius > 5 && random.nextInt(5) < 2, random.nextLong());
	}

	boolean contains(double x, double y, double z) {
		return this.centre.distanceToSqr(x, y, z) < (this.radius + 0.4) * (this.radius + 0.4);
	}

	double top() {
		return this.centre.y + this.radius + 0.5;
	}
}
