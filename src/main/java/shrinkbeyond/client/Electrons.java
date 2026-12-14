package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.depth.Ball;

/** The glowing dots that race around every spongy ball. */
final class Electrons {
	private static final int RANGE = 3;
	private static final int TRAIL = 14;

	private static BlockPos cube = BlockPos.ZERO;
	private static List<Ball> balls = List.of();

	private Electrons() {
	}

	static void draw(Vec3 camera, double time) {
		BlockPos now = BlockPos.containing(camera.scale(1.0 / Ball.SPACING));
		if (!now.equals(cube)) {
			cube = now;
			balls = new ArrayList<>();
			for (BlockPos pos : BlockPos.withinBoxByManhattanDistance(now, RANGE, RANGE, RANGE)) {
				Ball ball = Ball.at(pos.getX(), pos.getY(), pos.getZ());
				if (ball != null) {
					balls.add(ball);
				}
			}
		}
		Glow.draw(true, false, buffer -> {
			for (Ball ball : balls) {
				drawAround(buffer, ball, camera, time);
			}
		});
	}

	private static void drawAround(BufferBuilder buffer, Ball ball, Vec3 camera, double time) {
		RandomSource random = RandomSource.create(ball.seed());
		int count = 1 + random.nextInt(3);
		for (int i = 0; i < count; i++) {
			Vec3 axis = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
			Vec3 across = axis.cross(new Vec3(0.3, 1.0, 0.2)).normalize();
			Vec3 along = axis.cross(across);
			double radius = ball.radius() + 2.5 + i * 1.2;
			double speed = 0.9 / radius;
			double angle = random.nextDouble() * Mth.TWO_PI + time * speed;
			Vec3 centre = ball.centre().subtract(camera);
			double fade = 1.0 - centre.length() / (RANGE * Ball.SPACING);
			Vec3 last = spot(centre, across, along, radius, angle);
			for (int step = 1; step <= TRAIL && fade > 0.0; step++) {
				Vec3 next = spot(centre, across, along, radius, angle - step * 0.055);
				double strength = 1.0 - (double) step / TRAIL;
				double width = 0.16 * (strength + 1.0 / TRAIL);
				Glow.streak(buffer, last, next, width, 0.16 * strength, Glow.colour(0xFFF3B0, fade * width * 5.0), Glow.colour(0xFFC060, fade * strength * 0.8));
				last = next;
			}
		}
	}

	private static Vec3 spot(Vec3 centre, Vec3 across, Vec3 along, double radius, double angle) {
		return centre.add(across.scale(Math.cos(angle) * radius)).add(along.scale(Math.sin(angle) * radius));
	}
}
