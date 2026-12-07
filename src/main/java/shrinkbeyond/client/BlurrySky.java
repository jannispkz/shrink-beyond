package shrinkbeyond.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Soft blobs of orange, cream and brown, like the background of a photo that is out of focus. */
final class BlurrySky {
	private static final int COLUMNS = 72;
	private static final int ROWS = 36;
	private static final double RADIUS = 60.0;
	private static final Vec3 BROWN = new Vec3(0.42, 0.25, 0.11);
	private static final Vec3 ORANGE = new Vec3(0.84, 0.52, 0.22);
	private static final Vec3 CREAM = new Vec3(0.97, 0.84, 0.6);
	private static final SimplexNoise NOISE = new SimplexNoise(RandomSource.create(3));

	private BlurrySky() {
	}

	static void draw(Matrix4f view, double time) {
		BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
		for (int row = 0; row < ROWS; row++) {
			for (int column = 0; column < COLUMNS; column++) {
				corner(buffer, view, column, row, time);
				corner(buffer, view, column + 1, row, time);
				corner(buffer, view, column + 1, row + 1, time);
				corner(buffer, view, column, row + 1, time);
			}
		}
		RenderSystem.depthMask(false);
		RenderSystem.disableCull();
		RenderSystem.disableBlend();
		RenderSystem.setShader(GameRenderer::getPositionColorShader);
		BufferUploader.drawWithShader(buffer.buildOrThrow());
		RenderSystem.enableCull();
		RenderSystem.depthMask(true);
	}

	private static void corner(BufferBuilder buffer, Matrix4f view, int column, int row, double time) {
		double pitch = ((double) row / ROWS - 0.5) * Math.PI;
		double yaw = (double) (column % COLUMNS) / COLUMNS * Mth.TWO_PI;
		Vec3 spot = new Vec3(Math.cos(yaw) * Math.cos(pitch), Math.sin(pitch), Math.sin(yaw) * Math.cos(pitch));
		double value = NOISE.getValue(spot.x * 1.7 + time * 0.0006, spot.y * 1.7, spot.z * 1.7);
		Vec3 colour = value < 0.0 ? ORANGE.lerp(BROWN, Math.min(1.0, -value * 1.2)) : ORANGE.lerp(CREAM, Math.min(1.0, value * 1.2));
		buffer.addVertex(view, (float) (spot.x * RADIUS), (float) (spot.y * RADIUS), (float) (spot.z * RADIUS)).setColor((float) colour.x, (float) colour.y, (float) colour.z, 1.0F);
	}
}
