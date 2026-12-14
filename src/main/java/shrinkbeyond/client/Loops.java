package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Round things that float in the air of the deepest worlds: strings that shake, and soap bubbles that rise. */
final class Loops {
	private static final int CUBE = 22;
	private static final int RANGE = 2;

	private Loops() {
	}

	private interface Drawer {
		void draw(Vec3 centre, RandomSource random, double fade);
	}

	static void strings(Vec3 camera, double time) {
		Glow.draw(true, false, buffer -> scatter(camera, time, 0.0, (centre, random, fade) -> string(buffer, centre, random, fade, time)));
	}

	static void bubbles(Vec3 camera, double time) {
		Glow.draw(false, false, buffer -> scatter(camera, time, 0.03, (centre, random, fade) -> bubble(buffer, centre, random, fade, time)));
	}

	/** One loop in every cube around the camera. */
	private static void scatter(Vec3 camera, double time, double rise, Drawer drawer) {
		double risen = time * rise;
		BlockPos middle = BlockPos.containing(camera.subtract(0.0, risen, 0.0).scale(1.0 / CUBE));
		for (BlockPos cube : BlockPos.withinBoxByManhattanDistance(middle, RANGE, RANGE, RANGE)) {
			RandomSource random = RandomSource.create(Mth.getSeed(cube.getX(), cube.getY(), cube.getZ()));
			Vec3 inside = new Vec3(random.nextDouble(), random.nextDouble(), random.nextDouble());
			Vec3 centre = Vec3.atLowerCornerOf(cube).add(inside).scale(CUBE).add(0.0, risen, 0.0).subtract(camera);
			double fade = 1.0 - centre.length() / (RANGE * CUBE);
			if (fade > 0.0) {
				drawer.draw(centre, random, Math.min(1.0, fade * 2.5));
			}
		}
	}

	private static void string(BufferBuilder buffer, Vec3 centre, RandomSource random, double fade, double time) {
		Vec3 axis = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
		Vec3 across = axis.cross(new Vec3(0.3, 1.0, 0.2)).normalize();
		Vec3 along = axis.cross(across);
		double radius = 1.5 + random.nextDouble() * 3.0;
		int waves = 2 + random.nextInt(5);
		double shake = Math.sin(time * (0.25 + random.nextDouble() * 0.35)) * 0.28;
		float hue = random.nextFloat();

		int segments = 48;
		Vec3 last = null;
		for (int i = 0; i <= segments; i++) {
			double angle = i * Mth.TWO_PI / segments;
			double wave = Math.sin(angle * waves) * shake;
			Vec3 next = centre.add(across.scale(Math.cos(angle) * radius * (1.0 + wave))).add(along.scale(Math.sin(angle) * radius * (1.0 + wave))).add(axis.scale(wave * radius * 0.8));
			if (last != null) {
				int colour = Mth.hsvToRgb(Mth.frac(hue + (float) Math.abs(i * 2 - segments) / segments * 0.3F), 0.65F, 1.0F);
				Glow.streak(buffer, last, next, 0.03, 0.03, Glow.colour(colour, fade), Glow.colour(colour, fade));
				Glow.streak(buffer, last, next, 0.16, 0.16, Glow.colour(colour, fade * 0.22), Glow.colour(colour, fade * 0.22));
			}
			last = next;
		}
	}

	/** Only its edge shows, in all colours. */
	private static void bubble(BufferBuilder buffer, Vec3 centre, RandomSource random, double fade, double time) {
		double radius = 0.4 + random.nextDouble() * 2.0;
		Vec3 sight = centre.normalize();
		Vec3 right = sight.cross(new Vec3(0.0, 1.0, 0.0)).normalize();
		Vec3 up = right.cross(sight);
		double turn = random.nextDouble() + time * 0.002;
		int segments = 24;
		for (int i = 0; i < segments; i++) {
			Vec3 from = edge(right, up, i, segments);
			Vec3 to = edge(right, up, i + 1, segments);
			int colour = Mth.hsvToRgb((float) Mth.frac(turn + Math.abs(i * 2.0 - segments) / segments * 0.6), 0.45F, 1.0F);
			Glow.corner(buffer, centre.add(from.scale(radius)), Glow.colour(colour, fade * 0.8));
			Glow.corner(buffer, centre.add(to.scale(radius)), Glow.colour(colour, fade * 0.8));
			Glow.corner(buffer, centre.add(to.scale(radius * 0.7)), Glow.colour(colour, fade * 0.08));
			Glow.corner(buffer, centre.add(from.scale(radius * 0.7)), Glow.colour(colour, fade * 0.08));
		}
	}

	private static Vec3 edge(Vec3 right, Vec3 up, int segment, int segments) {
		double angle = segment * Mth.TWO_PI / segments;
		return right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
	}
}
