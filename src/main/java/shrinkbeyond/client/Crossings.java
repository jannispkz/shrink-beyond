package shrinkbeyond.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.world.phys.Vec3;

/**
 * Where two sheets of a plant cross, or the walls of leaves meet, two faces can end up in one spot. The graphics card
 * cannot tell which of them is in front, so they flicker. Here one of the two is lifted off the other, by less than anyone
 * can see.
 */
final class Crossings {
	private static final double STEP = 0.0005;
	/** Faces that share less than this much, in blocks, only touch. */
	private static final double TOUCH = 0.0005;
	private static final double PLANE = 10000.0;

	private record Placed(Vec3[] corners, Vec3 normal, int lift) {
	}

	private Crossings() {
	}

	/**
	 * The faces, some of them lifted.
	 *
	 * @param fixed faces that are drawn as well, and stay where they are
	 */
	static List<BakedQuad> apart(List<BakedQuad> fixed, List<BakedQuad> quads) {
		Map<List<Long>, List<Placed>> planes = new HashMap<>();
		for (BakedQuad quad : fixed) {
			Vec3 normal = ThickModel.normal(quad);
			Vec3[] corners = corners(quad);
			planes.computeIfAbsent(plane(corners, normal), key -> new ArrayList<>()).add(new Placed(corners, normal, 0));
		}
		List<BakedQuad> result = new ArrayList<>();
		for (BakedQuad quad : quads) {
			Vec3 normal = ThickModel.normal(quad);
			Vec3[] corners = corners(quad);
			int lift = 0;
			for (Placed other : near(planes, plane(corners, normal))) {
				if (other.lift >= lift && overlap(corners, other.corners, normal)) {
					lift = other.lift + 1;
				}
			}
			planes.computeIfAbsent(plane(corners, normal), key -> new ArrayList<>()).add(new Placed(corners, normal, lift));
			result.add(lift == 0 ? quad : ThickModel.moved(quad, normal.scale(lift * STEP)));
		}
		return result;
	}

	/** Those on a plane and, since nothing is ever quite exact, on the ones right next to it. */
	private static List<Placed> near(Map<List<Long>, List<Placed>> planes, List<Long> plane) {
		List<Placed> result = new ArrayList<>();
		for (int i = -1; i <= 1; i++) {
			result.addAll(planes.getOrDefault(List.of(plane.get(0), plane.get(1), plane.get(2), plane.get(3) + i), List.of()));
		}
		return result;
	}

	private static Vec3[] corners(BakedQuad quad) {
		return new Vec3[] {ThickModel.corner(quad, 0), ThickModel.corner(quad, 1), ThickModel.corner(quad, 2), ThickModel.corner(quad, 3)};
	}

	private static List<Long> plane(Vec3[] corners, Vec3 normal) {
		return List.of(
			Math.round(normal.x * 1000), Math.round(normal.y * 1000), Math.round(normal.z * 1000), Math.round(corners[0].dot(normal) * PLANE)
		);
	}

	/** Whether two faces on one plane share more than an edge: no line along a side of either keeps them apart. */
	private static boolean overlap(Vec3[] one, Vec3[] other, Vec3 normal) {
		return !isApart(one, other, normal) && !isApart(other, one, normal);
	}

	private static boolean isApart(Vec3[] one, Vec3[] other, Vec3 normal) {
		for (int i = 0; i < 2; i++) {
			Vec3 across = one[i + 1].subtract(one[i]).cross(normal);
			double length = across.length();
			if (length < 1.0E-6) {
				return true;
			}
			double[] own = Arrays.stream(one).mapToDouble(corner -> corner.dot(across) / length).sorted().toArray();
			double[] others = Arrays.stream(other).mapToDouble(corner -> corner.dot(across) / length).sorted().toArray();
			if (Math.min(own[3], others[3]) - Math.max(own[0], others[0]) < TOUCH) {
				return true;
			}
		}
		return false;
	}
}
