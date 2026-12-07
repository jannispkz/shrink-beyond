package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.depth.GapGenerator;

/** Little things floating everywhere in the small worlds. When you move fast, they rush past. */
final class Specks {
	private static final int COUNT = 900;

	/**
	 * @param box the specks repeat after this many blocks
	 * @param length how much longer than wide they are
	 */
	private record Look(double box, double size, int colour, double alpha, Vec3 drift, double length) {
		Look(double box, double size, int colour, double alpha, Vec3 drift) {
			this(box, size, colour, alpha, drift, 1.0);
		}
	}

	private Specks() {
	}

	@Nullable
	private static Look look(Depth depth, Vec3 camera) {
		return switch (depth) {
			case ATOMS, STRINGS, FOAM, WHITE -> null;
			case GAP -> {
				double deep = GapGenerator.SURFACE - camera.y;
				yield deep < 12.0 ? null : deep < 130.0
					? new Look(32.0, 0.022, 0xFFE2B8, Math.min(0.5, (deep - 12.0) / 60.0), new Vec3(0.004, 0.0, 0.003))
					: new Look(32.0, 0.03, 0xFF5A30, 0.8, new Vec3(0.004, 0.03, 0.003));
			}
			case MICROBES -> new Look(40.0, 0.022, 0xFFD8D0, 0.75, new Vec3(0.01, -0.004, 0.006));
			case INSIDE -> new Look(64.0, 0.035, 0xFFFFFF, 1.0, new Vec3(0.0, 0.012, 0.004));
			case MARBLES -> new Look(48.0, 0.04, 0xFFB070, 0.9, new Vec3(0.01, 0.03, 0.006));
			case NUMBERS -> new Look(64.0, 0.02, 0x40FF70, 0.8, new Vec3(0.0, -0.35, 0.0), 40.0);
		};
	}

	static void draw(Depth depth, Camera camera, Vec3 movement, double time) {
		Vec3 at = camera.getPosition();
		Look look = look(depth, at);
		if (look == null) {
			return;
		}
		Vec3 offset = at.subtract(look.drift.scale(time));
		Vec3 trail = movement.scale(movement.length() > 0.25 ? 0.8 : 0.0);
		Vec3 up = new Vec3(camera.getUpVector());
		Glow.draw(true, false, buffer -> {
			RandomSource random = RandomSource.create(99);
			for (int i = 0; i < COUNT; i++) {
				speck(buffer, look, offset, random, trail, up);
			}
		});
	}

	private static void speck(BufferBuilder buffer, Look look, Vec3 offset, RandomSource random, Vec3 trail, Vec3 up) {
		double half = look.box / 2.0;
		Vec3 spot = new Vec3(
			Mth.positiveModulo(random.nextDouble() * look.box - offset.x, look.box) - half,
			Mth.positiveModulo(random.nextDouble() * look.box - offset.y, look.box) - half,
			Mth.positiveModulo(random.nextDouble() * look.box - offset.z, look.box) - half
		);
		double size = look.size * (0.5 + random.nextDouble());
		double near = 1.0 - spot.length() / half;
		if (near > 0.0) {
			int colour = Glow.colour(look.colour, look.alpha * Math.min(1.0, near * 2.5));
			Vec3 length = up.scale(size * look.length).add(trail.scale(0.5));
			Glow.streak(buffer, spot.subtract(length), spot.add(length), size, size, colour, colour);
		}
	}
}
