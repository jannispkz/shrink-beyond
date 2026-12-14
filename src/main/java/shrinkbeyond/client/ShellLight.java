package shrinkbeyond.client;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndLightGetter;
import net.minecraft.world.level.LightLayer;
import shrinkbeyond.interact.Hideouts;
import shrinkbeyond.pixel.PixelGrid;

/**
 * The light inside a chest, barrel or the like, pixel by pixel. The game's own light knows nothing smaller than a
 * block, so this lets it in through the openings: from above it falls straight down, and otherwise it fades quickly.
 */
public final class ShellLight {
	private static final int BRIGHTEST = 15;
	/** Lost on the way from one pixel to the next. */
	private static final int FADE = 2;
	/** How bright it is where no light gets: dim, but never black. */
	private static final int DARKEST = 5;
	/** Worked out once for each shape, until the light around changes. */
	private static final Map<PixelGrid, Known> KNOWN = Collections.synchronizedMap(new WeakHashMap<>());

	/** Whether nothing else lights what is inside. */
	private final boolean only;
	private final byte[] block = new byte[PixelGrid.VOLUME];
	private final byte[] sky = new byte[PixelGrid.VOLUME];
	/** The brightest opening on each side of the block, packed, or -1 where a side has none. */
	private final int[] sides = new int[6];
	/** What shines on walls from further away, by the way they face and packed. */
	private final int[] walls;

	private record Known(long outside, ShellLight light) {
	}

	private ShellLight(boolean only, int[] walls) {
		this.only = only;
		this.walls = walls;
	}

	public static ShellLight of(BlockAndLightGetter level, BlockPos pos, PixelGrid pixels) {
		long outside = outside(level, pos);
		Known known = KNOWN.get(pixels);
		if (known == null || known.outside() != outside) {
			known = new Known(outside, work(pixels, outside));
			KNOWN.put(pixels, known);
		}
		return known.light();
	}

	/** The same light everywhere, or brighter where the game knows better. */
	static ShellLight even(int packed) {
		return even(packed, new int[6], false);
	}

	/**
	 * The same light everywhere, and nothing from the game.
	 *
	 * @param walls what shines on the walls instead where that is brighter, by the way they face
	 */
	static ShellLight even(int packed, int[] walls) {
		return even(packed, walls, true);
	}

	private static ShellLight even(int packed, int[] walls, boolean only) {
		ShellLight light = new ShellLight(only, walls);
		Arrays.fill(light.block, (byte) LightCoordsUtil.block(packed));
		Arrays.fill(light.sky, (byte) LightCoordsUtil.sky(packed));
		Arrays.fill(light.sides, packed);
		return light;
	}

	boolean isOnly() {
		return this.only;
	}

	/** At one pixel, packed like all light of the game. */
	public int at(int index) {
		return LightCoordsUtil.pack(this.block[index], this.sky[index]);
	}

	/** On a wall that faces one way and has this pixel in front of it. */
	int on(Direction side, int index) {
		int far = this.walls[side.ordinal()];
		return LightCoordsUtil.pack(Math.max(this.block[index], LightCoordsUtil.block(far)), Math.max(this.sky[index], LightCoordsUtil.sky(far)));
	}

	/** What lights up whatever is seen through the openings on this side. -1 when there are none. */
	public int through(Direction side) {
		return this.sides[side.ordinal()];
	}

	/** Eight bits of light for each of the six blocks around. */
	private static long outside(BlockAndLightGetter level, BlockPos pos) {
		long outside = 0;
		for (Direction side : Direction.values()) {
			BlockPos next = pos.relative(side);
			// A chest lets the game's light through, but nothing gets from inside one into another.
			if (!Hideouts.isHidingPlace(level.getBlockState(next))) {
				long light = level.getBrightness(LightLayer.BLOCK, next) | level.getBrightness(LightLayer.SKY, next) << 4;
				outside |= light << side.ordinal() * 8;
			}
		}
		return outside;
	}

	private static ShellLight work(PixelGrid pixels, long outside) {
		ShellLight light = new ShellLight(true, new int[6]);
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			if (pixels.isFilled(i)) {
				continue;
			}
			for (Direction side : Direction.values()) {
				if (next(i, side) < 0) {
					int from = (int) (outside >>> side.ordinal() * 8);
					light.block[i] = (byte) Math.max(light.block[i], from & 15);
					light.sky[i] = (byte) Math.max(light.sky[i], from >> 4 & 15);
				}
			}
		}
		spread(pixels, light.block, false);
		spread(pixels, light.sky, true);

		Arrays.fill(light.sides, -1);
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			if (pixels.isFilled(i)) {
				continue;
			}
			light.block[i] = (byte) Math.max(light.block[i], DARKEST);
			for (Direction side : Direction.values()) {
				if (next(i, side) < 0) {
					int before = light.sides[side.ordinal()];
					light.sides[side.ordinal()] = before < 0 ? light.at(i) : LightCoordsUtil.pack(
						Math.max(LightCoordsUtil.block(before), light.block[i]), Math.max(LightCoordsUtil.sky(before), light.sky[i])
					);
				}
			}
		}
		return light;
	}

	private static void spread(PixelGrid pixels, byte[] light, boolean sky) {
		for (int level = BRIGHTEST; level > FADE; level--) {
			// From the top down, so daylight reaches the floor in one go.
			for (int i = PixelGrid.VOLUME - 1; i >= 0; i--) {
				if (light[i] != level) {
					continue;
				}
				for (Direction side : Direction.values()) {
					int next = next(i, side);
					if (next < 0 || pixels.isFilled(next)) {
						continue;
					}
					int reaches = sky && level == BRIGHTEST && side == Direction.DOWN ? level : level - FADE;
					light[next] = (byte) Math.max(light[next], reaches);
				}
			}
		}
	}

	/** The pixel next to this one, or -1 when that is outside the block. */
	private static int next(int index, Direction side) {
		int x = (index & 15) + side.getStepX();
		int y = (index >> 8) + side.getStepY();
		int z = (index >> 4 & 15) + side.getStepZ();
		return ((x | y | z) & ~15) == 0 ? PixelGrid.index(x, y, z) : -1;
	}
}
