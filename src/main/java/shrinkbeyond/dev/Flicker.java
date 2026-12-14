package shrinkbeyond.dev;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Catches everything that is drawn and looks for two faces in one spot. The graphics card cannot tell which of them is in
 * front, so the two flicker, also known as z-fighting.
 */
final class Flicker implements VertexConsumer {
	/** Faces closer to each other than this, in blocks, are in one spot for the graphics card when seen from some way off. */
	private static final double CLOSE = 0.0002;
	/** Narrower strips than this are how faces reach over each other at their edges so that no gaps show. */
	private static final double STRIP = 0.0006;
	private static final int SAMPLES = 24;
	/** A spot of a texture that is at least this solid, out of 255, hides everything behind it. */
	private static final int SOLID = 250;
	/** How different two colours have to be for anyone to see it. */
	private static final int DIFFERENT = 20;

	/** The colours of a texture or atlas. The first 8 bits are for how solid it is, then blue, green and red. */
	record Skin(int width, int height, int[] pixels) {
		int at(double u, double v) {
			int x = Math.clamp((int) (u * this.width), 0, this.width - 1);
			int y = Math.clamp((int) (v * this.height), 0, this.height - 1);
			return this.pixels[y * this.width + x];
		}
	}

	private record Face(String name, Skin skin, boolean solid, boolean given, Vec3[] corners, Vec3 normal, double[] u, double[] v, int[] colors) {
		/** Where a spot on the face is, going from the first corner to the second and to the fourth. */
		double[] place(Vec3 spot) {
			Vec3 one = this.corners[1].subtract(this.corners[0]);
			Vec3 three = this.corners[3].subtract(this.corners[0]);
			Vec3 away = spot.subtract(this.corners[0]);
			double oneOne = one.dot(one);
			double oneThree = one.dot(three);
			double threeThree = three.dot(three);
			double whole = oneOne * threeThree - oneThree * oneThree;
			return new double[] {
				(away.dot(one) * threeThree - away.dot(three) * oneThree) / whole, (away.dot(three) * oneOne - away.dot(one) * oneThree) / whole
			};
		}

		/** The blue, green and red that are to be seen at a spot and how solid it is there, or null when there is nothing. */
		@Nullable
		int[] look(Vec3 spot) {
			double[] place = this.place(spot);
			int texel = this.skin.at(mix(this.u, place), mix(this.v, place));
			if (!this.solid && (texel >>> 24) < 26) {
				return null;
			}
			int[] color = {0, 0, 0, this.solid ? 255 : texel >>> 24};
			for (int i = 0; i < 3; i++) {
				int shift = i * 8;
				double[] own = new double[4];
				for (int corner = 0; corner < 4; corner++) {
					own[corner] = this.colors[corner] >> shift & 255;
				}
				color[i] = (int) ((texel >> shift & 255) * mix(own, place) / 255);
			}
			return color;
		}

		private static double mix(double[] corners, double[] place) {
			return corners[0] + place[0] * (corners[1] - corners[0]) + place[1] * (corners[3] - corners[0]);
		}
	}

	private final List<Face> faces = new ArrayList<>();
	private final double[][] spots = new double[4][];
	private final double[] u = new double[4];
	private final double[] v = new double[4];
	private final int[] colors = new int[4];
	private int corner = -1;
	private String name = "";
	private Skin skin;
	private boolean solid;
	private boolean given;
	private boolean bothSides;

	/**
	 * Says what is drawn from now on.
	 *
	 * @param solid whether see-through parts of the texture are drawn as well
	 */
	Flicker with(String name, Skin skin, boolean solid) {
		this.finish();
		this.name = name;
		this.skin = skin;
		this.solid = solid;
		return this;
	}

	/** Whether the next ones are the game's own, like a whole block next door. Those only count together with one that is not. */
	Flicker given(boolean given) {
		this.finish();
		this.given = given;
		return this;
	}

	/** For things whose faces are drawn from behind as well. */
	Flicker bothSides() {
		this.bothSides = true;
		return this;
	}

	@Override
	public VertexConsumer addVertex(float x, float y, float z) {
		if (this.corner == 3) {
			this.finish();
		}
		this.corner++;
		this.spots[this.corner] = new double[] {x, y, z};
		this.colors[this.corner] = -1;
		return this;
	}

	@Override
	public VertexConsumer setColor(int red, int green, int blue, int alpha) {
		this.colors[this.corner] = alpha << 24 | blue << 16 | green << 8 | red;
		return this;
	}

	@Override
	public VertexConsumer setColor(int color) {
		return this.setColor(color >> 16 & 255, color >> 8 & 255, color & 255, color >>> 24);
	}

	@Override
	public VertexConsumer setUv(float u, float v) {
		this.u[this.corner] = u;
		this.v[this.corner] = v;
		return this;
	}

	@Override
	public VertexConsumer setUv1(int u, int v) {
		return this;
	}

	@Override
	public VertexConsumer setUv2(int u, int v) {
		return this;
	}

	@Override
	public VertexConsumer setNormal(float x, float y, float z) {
		return this;
	}

	@Override
	public VertexConsumer setUv3(float u, float v) {
		return this;
	}

	@Override
	public VertexConsumer setLineWidth(float width) {
		return this;
	}

	private void finish() {
		if (this.corner == 3) {
			Vec3[] corners = Arrays.stream(this.spots).map(spot -> new Vec3(spot[0], spot[1], spot[2])).toArray(Vec3[]::new);
			Vec3 normal = corners[1].subtract(corners[0]).cross(corners[3].subtract(corners[0]));
			// A box without depth has sides that are only lines.
			if (normal.lengthSqr() > 1.0E-14) {
				this.faces.add(new Face(this.name, this.skin, this.solid, this.given, corners, normal.scale(1.0 / normal.length()), this.u.clone(), this.v.clone(), this.colors.clone()));
			}
		}
		this.corner = -1;
	}

	/** Every pair of faces that flickers, in words. */
	List<String> find() {
		this.finish();
		List<String> found = new ArrayList<>();
		Map<List<Long>, List<Face>> layers = new HashMap<>();
		for (Face face : this.faces) {
			Vec3 normal = face.normal;
			if (this.bothSides && normal.x + normal.y * 0.9 + normal.z * 0.8 < 0) {
				normal = normal.scale(-1);
			}
			long layer = Math.round(face.corners[0].dot(normal) / CLOSE);
			List<Long> way = List.of(Math.round(normal.x * 500), Math.round(normal.y * 500), Math.round(normal.z * 500));
			// Two that are close may still fall on either side of where one layer ends.
			for (long near = layer - 1; near <= layer + 1; near++) {
				for (Face other : layers.getOrDefault(List.of(way.get(0), way.get(1), way.get(2), near), List.of())) {
					String clash = clash(other, face);
					if (clash != null) {
						found.add(clash);
					}
				}
			}
			layers.computeIfAbsent(List.of(way.get(0), way.get(1), way.get(2), layer), key -> new ArrayList<>()).add(face);
		}
		return found;
	}

	@Nullable
	private static String clash(Face one, Face other) {
		if (one.given && other.given || Math.abs(other.corners[0].subtract(one.corners[0]).dot(one.normal)) > CLOSE) {
			return null;
		}
		// Drawn over exactly the same corners, the later one always wins. That is how the game puts grass over dirt.
		boolean same = true;
		for (int i = 0; i < 4; i++) {
			same &= one.corners[i].distanceToSqr(other.corners[i]) < 1.0E-12;
		}
		if (same) {
			return null;
		}
		Vec3 right = one.corners[1].subtract(one.corners[0]).normalize();
		Vec3 up = one.normal.cross(right);
		List<double[]> shared = new ArrayList<>();
		for (Vec3 corner : one.corners) {
			shared.add(new double[] {corner.dot(right), corner.dot(up)});
		}
		double[][] edge = Arrays.stream(other.corners).map(corner -> new double[] {corner.dot(right), corner.dot(up)}).toArray(double[][]::new);
		double turn = area(List.of(edge));
		for (int i = 0; i < 4 && !shared.isEmpty(); i++) {
			shared = cut(shared, edge[i], edge[(i + 1) % 4], Math.signum(turn));
		}
		if (shared.size() < 3) {
			return null;
		}
		double[] low = {Double.MAX_VALUE, Double.MAX_VALUE};
		double[] high = {-Double.MAX_VALUE, -Double.MAX_VALUE};
		for (double[] corner : shared) {
			for (int i = 0; i < 2; i++) {
				low[i] = Math.min(low[i], corner[i]);
				high[i] = Math.max(high[i], corner[i]);
			}
		}
		if (Math.abs(area(shared)) <= Math.max(high[0] - low[0], high[1] - low[1]) * STRIP) {
			return null;
		}
		double depth = one.corners[0].dot(one.normal);
		for (int i = 0; i < SAMPLES; i++) {
			for (int j = 0; j < SAMPLES; j++) {
				double[] at = {low[0] + (i + 0.5) / SAMPLES * (high[0] - low[0]), low[1] + (j + 0.5) / SAMPLES * (high[1] - low[1])};
				if (!contains(shared, at)) {
					continue;
				}
				Vec3 spot = right.scale(at[0]).add(up.scale(at[1])).add(one.normal.scale(depth));
				int[] color = one.look(spot);
				int[] over = other.look(spot);
				if (color == null || over == null) {
					continue;
				}
				// Where two boxes touch, neither of the sides between them can be seen, unless one can be looked through.
				if (one.normal.dot(other.normal) < 0.0 && color[3] >= SOLID && over[3] >= SOLID) {
					continue;
				}
				int different = 0;
				for (int k = 0; k < 3; k++) {
					different = Math.max(different, Math.abs(color[k] - over[k]));
				}
				if (different >= DIFFERENT) {
					return String.format(
						Locale.ROOT, "%s and %s at %.2f %.2f %.2f, facing %.1f %.1f %.1f, over %.3f by %.3f", one.name, other.name, spot.x * 16, spot.y * 16, spot.z * 16,
						one.normal.x, one.normal.y, one.normal.z, (high[0] - low[0]) * 16, (high[1] - low[1]) * 16
					);
				}
			}
		}
		return null;
	}

	private static double area(List<double[]> shape) {
		double sum = 0.0;
		for (int i = 0; i < shape.size(); i++) {
			double[] from = shape.get(i);
			double[] to = shape.get((i + 1) % shape.size());
			sum += from[0] * to[1] - to[0] * from[1];
		}
		return sum / 2.0;
	}

	/** The part of a shape on the inner side of a line. */
	private static List<double[]> cut(List<double[]> shape, double[] from, double[] to, double turn) {
		List<double[]> left = new ArrayList<>();
		for (int i = 0; i < shape.size(); i++) {
			double[] here = shape.get(i);
			double[] next = shape.get((i + 1) % shape.size());
			double inside = side(from, to, here) * turn;
			double nextInside = side(from, to, next) * turn;
			if (inside >= 0.0) {
				left.add(here);
			}
			if (inside >= 0.0 != nextInside >= 0.0) {
				double part = inside / (inside - nextInside);
				left.add(new double[] {here[0] + part * (next[0] - here[0]), here[1] + part * (next[1] - here[1])});
			}
		}
		return left;
	}

	private static double side(double[] from, double[] to, double[] spot) {
		return (to[0] - from[0]) * (spot[1] - from[1]) - (to[1] - from[1]) * (spot[0] - from[0]);
	}

	private static boolean contains(List<double[]> shape, double[] spot) {
		double turn = Math.signum(area(shape));
		for (int i = 0; i < shape.size(); i++) {
			if (side(shape.get(i), shape.get((i + 1) % shape.size()), spot) * turn < 0.0) {
				return false;
			}
		}
		return true;
	}
}
