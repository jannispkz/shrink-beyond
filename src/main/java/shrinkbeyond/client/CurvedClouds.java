package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The game builds its clouds out of squares nearly a hundred blocks wide, and leaves out the faces nobody could see over
 * flat ground. Bent around a ball those squares come apart, and the missing faces show. So here are the same clouds in
 * small pieces, with tops and bottoms.
 */
public final class CurvedClouds {
	/** Cells of the sheet of clouds each way from the middle. */
	private static final int REACH = 32;
	/** Cells that share one face. */
	private static final int PIECE = 2;
	private static final float TEXEL = 1.0F / 256.0F;
	private static final float INSET = 1.0F / 1024.0F;

	private CurvedClouds() {
	}

	/** The same numbers as the game's own clouds take, in cells for x and z and in blocks for y. */
	public static MeshData build(Tesselator tesselator, double x, double y, double z, Vec3 colour, boolean thick) {
		float u = Mth.floor(x) * TEXEL;
		float v = Mth.floor(z) * TEXEL;
		float low = (float) Math.floor(y / 4.0) * 4.0F;
		float high = low + 4.0F - INSET;
		BufferBuilder buffer = tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
		for (int cellX = -REACH; cellX < REACH; cellX += PIECE) {
			for (int cellZ = -REACH; cellZ < REACH; cellZ += PIECE) {
				for (int side = 0; side < (thick ? 2 : 1); side++) {
					float height = side == 0 ? low : high;
					float shade = side == 0 && thick ? 0.7F : 1.0F;
					for (int corner = 0; corner < 4; corner++) {
						float cornerX = cellX + (corner == 1 || corner == 2 ? PIECE : 0);
						float cornerZ = cellZ + (corner < 2 ? PIECE : 0);
						corner(buffer, cornerX, height, cornerZ, u + cornerX * TEXEL, v + cornerZ * TEXEL, colour, shade, 0.0F, side == 0 ? -1.0F : 1.0F, 0.0F);
					}
				}
			}
		}
		if (!thick) {
			return buffer.buildOrThrow();
		}
		// The walls, each one only on the side that can face the middle.
		for (int cell = -REACH; cell < REACH; cell++) {
			for (int along = -REACH; along < REACH; along += PIECE) {
				for (int side = -1; side <= 1; side += 2) {
					if (side < 0 ? cell < -1 : cell > 1) {
						continue;
					}
					float at = side < 0 ? cell : cell + 1 - INSET;
					for (int corner = 0; corner < 4; corner++) {
						float height = corner == 1 || corner == 2 ? low + 4.0F : low;
						float far = along + (corner < 2 ? PIECE : 0);
						corner(buffer, at, height, far, u + (cell + 0.5F) * TEXEL, v + far * TEXEL, colour, 0.9F, side, 0.0F, 0.0F);
					}
					for (int corner = 0; corner < 4; corner++) {
						float height = corner == 1 || corner == 2 ? low + 4.0F : low;
						float far = along + (corner < 2 ? PIECE : 0);
						corner(buffer, far, height, at, u + far * TEXEL, v + (cell + 0.5F) * TEXEL, colour, 0.8F, 0.0F, 0.0F, side);
					}
				}
			}
		}
		return buffer.buildOrThrow();
	}

	private static void corner(
		BufferBuilder buffer, float x, float y, float z, float u, float v, Vec3 colour, float shade,
		float normalX, float normalY, float normalZ
	) {
		buffer.addVertex(x, y, z)
			.setUv(u, v)
			.setColor((float) colour.x * shade, (float) colour.y * shade, (float) colour.z * shade, 0.8F)
			.setNormal(normalX, normalY, normalZ);
	}
}
