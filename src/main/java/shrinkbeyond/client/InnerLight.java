package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.QuadInstance;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.LightCoordsUtil;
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
			: brighter(dim(packed, light.ambientLamps(), light.ambientSky()), LightCoordsUtil.pack(light.lampsAt(x, y, z), light.skyAt(x, y, z)));
	}

	private static int pixel(double at) {
		return Math.clamp(Mth.floor(at * 16.0), 0, 15);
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
	static void dim(@Nullable PixelLight light, QuadInstance corners) {
		for (int i = 0; i < 4 && light != null; i++) {
			corners.setLightCoords(i, dim(corners.getLightCoords(i), light.ambientLamps(), light.ambientSky()));
		}
	}
}
