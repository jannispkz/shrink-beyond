package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.depth.WhiteGenerator;

/** The golden light that shines out of the holes in the white world. */
final class HomeLight {
	private static final int GOLD = 0xFFB52E;
	private static final double RANGE = 96.0;
	private static final double HEIGHT = 26.0;
	private static final int SPARKS = 40;

	private HomeLight() {
	}

	static void draw(Vec3 camera, double time) {
		int cellX = Mth.floor(camera.x / WhiteGenerator.CELL);
		int cellZ = Mth.floor(camera.z / WhiteGenerator.CELL);
		Glow.draw(false, false, buffer -> {
			for (int x = cellX - 2; x <= cellX + 2; x++) {
				for (int z = cellZ - 2; z <= cellZ + 2; z++) {
					BlockPos hole = WhiteGenerator.hole(x, z);
					Vec3 bottom = new Vec3(hole.getX() + 1.0, WhiteGenerator.FLOOR + 1.0, hole.getZ() + 1.0).subtract(camera);
					double fade = 1.0 - bottom.horizontalDistance() / RANGE;
					if (fade > 0.0) {
						beam(buffer, bottom, Math.sqrt(fade) * (0.9 + 0.1 * Math.sin(time * 0.05)));
						sparks(buffer, bottom, fade, time, hole.asLong());
					}
				}
			}
		});
	}

	private static void beam(BufferBuilder buffer, Vec3 bottom, double strength) {
		Vec3 top = bottom.add(0.0, HEIGHT, 0.0);
		for (double width = 0.4; width <= 2.2; width += 0.15) {
			Glow.streak(buffer, bottom, top, width, width * 1.3, Glow.colour(GOLD, strength * 0.06), GOLD);
		}
	}

	private static void sparks(BufferBuilder buffer, Vec3 bottom, double fade, double time, long seed) {
		RandomSource random = RandomSource.create(seed);
		for (int i = 0; i < SPARKS; i++) {
			double risen = Mth.frac(random.nextDouble() + time * 0.003 * (0.5 + random.nextDouble()));
			Vec3 spot = bottom.add((random.nextDouble() * 2.4 - 1.2) * (1.0 + risen), risen * 14.0 - 2.0, (random.nextDouble() * 2.4 - 1.2) * (1.0 + risen));
			int colour = Glow.colour(GOLD, fade * (1.0 - risen));
			Glow.streak(buffer, spot, spot.add(0.0, 0.12, 0.0), 0.06, 0.06, colour, colour);
		}
	}
}
