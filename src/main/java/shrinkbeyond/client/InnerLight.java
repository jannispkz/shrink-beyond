package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.pixel.PixelLight;

/** Lights what is inside a block pixel by pixel: what is drawn there, and what moves there. */
public final class InnerLight {
	/** How long it may take until something that moves notices a new lamp. */
	private static final int TICKS = 2;
	private static final Map<BlockPos, Known> KNOWN = new HashMap<>();
	private static long cleared;

	private record Known(long time, @Nullable PixelLight light) {
	}

	private InnerLight() {
	}

	/** The light at a spot for something tiny, when the game has that much for the whole block. */
	public static int at(Level level, Vec3 at, int packed) {
		BlockPos pos = BlockPos.containing(at);
		return at(around(level, pos), pixel(at.x - pos.getX()), pixel(at.y - pos.getY()), pixel(at.z - pos.getZ()), packed);
	}

	static int at(@Nullable PixelLight light, int x, int y, int z, int packed) {
		return light == null ? packed
			: brighter(dim(packed, light.ambientLamps(), light.ambientSky()), LightTexture.pack(light.lampsAt(x, y, z), light.skyAt(x, y, z)));
	}

	private static int pixel(double at) {
		return Mth.clamp(Mth.floor(at * 16.0), 0, 15);
	}

	@Nullable
	static PixelLight around(Level level, BlockPos pos) {
		long time = level.getGameTime();
		if (Math.abs(time - cleared) > 100) {
			KNOWN.values().removeIf(known -> Math.abs(time - known.time) > TICKS);
			cleared = time;
		}
		Known known = KNOWN.get(pos);
		if (known == null || Math.abs(time - known.time) >= TICKS) {
			known = new Known(time, PixelLight.around(level, pos));
			KNOWN.put(pos.immutable(), known);
		}
		return known.light;
	}

	/** The brighter of two, each of the light of lamps and of the sky. */
	static int brighter(int light, int other) {
		return Math.max(light & 0xFFFF, other & 0xFFFF) | Math.max(light >>> 16, other >>> 16) << 16;
	}

	/** No more light than this, of lamps and of the sky. */
	private static int dim(int light, float lamps, float sky) {
		return Math.min(light & 0xFFFF, (int) (lamps * 16.0F)) | Math.min(light >>> 16, (int) (sky * 16.0F)) << 16;
	}

	/** For drawing what is inside a block of pixels: the game lights that by the whole block. */
	public static VertexConsumer inside(@Nullable PixelLight light, VertexConsumer vertices) {
		return light == null ? vertices : new Inside(vertices, light.ambientLamps(), light.ambientSky());
	}

	private record Inside(VertexConsumer vertices, float lamps, float sky) implements VertexConsumer {
		@Override
		public void putBulkData(
			PoseStack.Pose pose, BakedQuad quad, float[] shade, float red, float green, float blue, float alpha, int[] lights, int overlay, boolean ownColor
		) {
			int[] dimmed = new int[lights.length];
			for (int i = 0; i < lights.length; i++) {
				dimmed[i] = dim(lights[i], this.lamps, this.sky);
			}
			this.vertices.putBulkData(pose, quad, shade, red, green, blue, alpha, dimmed, overlay, ownColor);
		}

		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			return this.vertices.addVertex(x, y, z);
		}

		@Override
		public VertexConsumer setColor(int red, int green, int blue, int alpha) {
			return this.vertices.setColor(red, green, blue, alpha);
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			return this.vertices.setUv(u, v);
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			return this.vertices.setUv1(u, v);
		}

		@Override
		public VertexConsumer setUv2(int u, int v) {
			return this.vertices.setUv2(u, v);
		}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			return this.vertices.setNormal(x, y, z);
		}
	}
}
