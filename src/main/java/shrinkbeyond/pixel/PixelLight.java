package shrinkbeyond.pixel;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Light pixel by pixel. The game only knows how bright a whole block is. To someone tiny a little torch is a torch: as
 * bright as any right next to it, a step darker with every pixel, and nothing solid lets it through. It shines into the
 * blocks next door, and no lamp reaches further than that. And into a room dug out of a block the daylight comes through
 * the door and the windows.
 */
public final class PixelLight {
	private static final int SIZE = PixelGrid.SIZE;
	/** A block and all the ones around it. */
	private static final int WIDE = 3 * SIZE;
	/** A block and the first pixel of the ones around it. */
	private static final int RIM = SIZE + 2;
	private static final int BRIGHTEST = 15;
	/** How many blocks with lamps to remember the light of. Each of them shines into all the ones around it. */
	private static final int REMEMBERED = 64;
	private static final Map<PixelGrid, Known> KNOWN = Collections.synchronizedMap(new LinkedHashMap<>(REMEMBERED, 0.75F, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<PixelGrid, Known> eldest) {
			return this.size() > REMEMBERED;
		}
	});
	/** How far to look for other light than that of little lamps, in blocks. */
	private static final int SEARCH = 6;
	/** How much of the light the game has for a whole block is left in a room where neither lamp nor window shines. */
	private static final float AMBIENT = 0.3F;
	/** How far into a block the daylight gets before it fades. What is dug no deeper looks the same as it does outside. */
	private static final int DAYLIGHT_REACHES = 3;
	/** How many pixels of other blocks can be seen inside before this is no room of its own. The game lights those. */
	private static final float NO_ROOM = 16.0F;

	/** @param around the pixels of each block around, or whether it is solid */
	private record Known(Object[] around, byte[] light) {
	}

	private final Object[] around;
	/** Null when there is no little lamp near. */
	@Nullable
	private byte[] lamps;
	/** Counted like the lamps. Null when this is no room, or there is no daylight. */
	@Nullable
	private byte[] sky;
	/** How bright it is where none of that gets to, from 0 to 15. */
	private float ambientLamps = BRIGHTEST;
	private float ambientSky = BRIGHTEST;

	private PixelLight(Object[] around) {
		this.around = around;
	}

	/** The light in a block and in the first pixels around it, or null when the game knows all there is to know about it. */
	@Nullable
	public static PixelLight around(BlockAndTintGetter level, BlockPos pos) {
		PixelLight found = new PixelLight(look(level, pos));
		for (int block = 0; block < 27; block++) {
			BlockPos at = next(pos, block);
			if (found.around[block] instanceof PixelGrid grid && isLit(level.getBlockState(at))) {
				found.add(of(level, at, grid), pos.subtract(at));
			}
		}
		if (found.around[13] instanceof PixelGrid grid) {
			float room = room(level, pos, grid);
			int daylight = level.getBrightness(LightLayer.SKY, pos);
			if (room > 0.0F && daylight > 0) {
				found.sky = found.daylight(level, pos, daylight);
				found.ambientSky = daylight * Mth.lerp(room, 1.0F, AMBIENT);
			}
			if (room > 0.0F && found.lamps != null) {
				int all = Math.max(level.getBrightness(LightLayer.BLOCK, pos), level.getBlockState(pos).getLightEmission());
				found.ambientLamps = Math.max(all * Mth.lerp(room, 1.0F, AMBIENT), Math.min(all, fromElsewhere(level, pos, all)));
			}
		}
		return found.lamps == null && found.sky == null ? null : found;
	}

	/** From 0 when much of what is seen inside are other blocks, to 1 when all of it is its own. */
	private static float room(BlockGetter level, BlockPos pos, PixelGrid grid) {
		int others = 0;
		for (Direction side : Direction.values()) {
			Object next = lookAt(level, pos.relative(side));
			for (int i = 0; i < SIZE * SIZE && next != Boolean.FALSE; i++) {
				if (!grid.pixel(atEdge(side, i)).hidesOthers()
					&& (next == Boolean.TRUE || ((PixelGrid) next).pixel(atEdge(side.getOpposite(), i)).hidesOthers())) {
					others++;
				}
			}
		}
		return Math.max(0.0F, 1.0F - others / NO_ROOM);
	}

	/** One of the pixels on a side of the block. */
	private static int atEdge(Direction side, int i) {
		int edge = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? SIZE - 1 : 0;
		return switch (side.getAxis()) {
			case X -> PixelGrid.index(edge, i >> 4, i & 15);
			case Y -> PixelGrid.index(i & 15, edge, i >> 4);
			case Z -> PixelGrid.index(i & 15, i >> 4, edge);
		};
	}

	/**
	 * Daylight falls straight down, and fades with every pixel to the side. It may come through the blocks next door, and
	 * gets no further than that.
	 *
	 * @param most what the game has for the whole block
	 */
	private byte[] daylight(BlockAndTintGetter level, BlockPos pos, int most) {
		byte[] light = new byte[WIDE * WIDE * WIDE];
		IntArrayList[] shining = lists();
		int[] given = new int[27];
		for (int block = 0; block < 27; block++) {
			BlockPos at = next(pos, block);
			int all = Math.min(BRIGHTEST, level.getBrightness(LightLayer.SKY, at));
			given[block] = this.around[block] instanceof PixelGrid grid && all > 0 ? (int) (all * Mth.lerp(room(level, at, grid), 1.0F, AMBIENT)) : all;
		}
		for (int block = 0; block < 27; block++) {
			if (!(this.around[block] instanceof PixelGrid grid)) {
				continue;
			}
			for (Direction side : Direction.values()) {
				int x = block % 3 + side.getStepX();
				int y = block / 9 + side.getStepY();
				int z = block / 3 % 3 + side.getStepZ();
				int bright = x < 0 || y < 0 || z < 0 || x > 2 || y > 2 || z > 2 ? 0 : given[(y * 3 + z) * 3 + x];
				for (int i = 0; i < SIZE * SIZE && bright > 0; i++) {
					int pixel = atEdge(side, i);
					int edgeX = block % 3 * SIZE + (pixel & 15);
					int edgeY = block / 9 * SIZE + (pixel >> 8);
					int edgeZ = block / 3 % 3 * SIZE + (pixel >> 4 & 15);
					int at = index(edgeX, edgeY, edgeZ);
					if (light[at] < bright && !grid.pixel(pixel).hidesOthers()
						&& isClear(this.around, edgeX + side.getStepX(), edgeY + side.getStepY(), edgeZ + side.getStepZ())) {
						light[at] = (byte) bright;
						shining[bright].add(at);
					}
				}
			}
		}
		spread(light, shining, this.around, true);
		byte[] near = new byte[RIM * RIM * RIM];
		int to = 0;
		for (int y = SIZE - 1; y < SIZE - 1 + RIM; y++) {
			for (int z = SIZE - 1; z < SIZE - 1 + RIM; z++) {
				for (int x = SIZE - 1; x < SIZE - 1 + RIM; x++, to++) {
					int block = (y / SIZE * 3 + z / SIZE) * 3 + x / SIZE;
					int bright = this.around[block] instanceof PixelGrid ? light[index(x, y, z)] : given[block];
					near[to] = bright == 0 ? 0 : (byte) Math.min(most, bright + DAYLIGHT_REACHES);
				}
			}
		}
		return near;
	}

	private static IntArrayList[] lists() {
		IntArrayList[] lists = new IntArrayList[BRIGHTEST + 1];
		for (int i = 0; i <= BRIGHTEST; i++) {
			lists[i] = new IntArrayList();
		}
		return lists;
	}

	private static boolean isLit(BlockState state) {
		return state.getBlock() instanceof PixelBlock && state.getValue(PixelBlock.LIGHT) > 0;
	}

	private static BlockPos next(BlockPos pos, int block) {
		return pos.offset(block % 3 - 1, block / 9 - 1, block / 3 % 3 - 1);
	}

	private static Object[] look(BlockGetter level, BlockPos pos) {
		Object[] around = new Object[27];
		for (int block = 0; block < 27; block++) {
			around[block] = lookAt(level, next(pos, block));
		}
		return around;
	}

	/** The pixels in a block. For one without, whether it is solid. */
	private static Object lookAt(BlockGetter level, BlockPos pos) {
		return level.getBlockEntity(pos) instanceof PixelBlockEntity pixels ? pixels.grid() : (Object) level.getBlockState(pos).isSolidRender(level, pos);
	}

	/** What the lamps in one block give to it and to all the ones around it. */
	private static byte[] of(BlockGetter level, BlockPos pos, PixelGrid grid) {
		Object[] around = look(level, pos);
		Known known = KNOWN.get(grid);
		if (known == null || !Arrays.equals(known.around, around)) {
			known = new Known(around, spread(grid, around));
			KNOWN.put(grid, known);
		}
		return known.light;
	}

	private static byte[] spread(PixelGrid grid, Object[] around) {
		byte[] light = new byte[WIDE * WIDE * WIDE];
		IntArrayList[] shining = lists();
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			int bright = Math.min(BRIGHTEST, grid.get(i).getLightEmission());
			if (bright > 0) {
				int at = index(SIZE + (i & 15), SIZE + (i >> 8), SIZE + (i >> 4 & 15));
				light[at] = (byte) bright;
				shining[bright].add(at);
			}
		}
		spread(light, shining, around, false);
		return light;
	}

	/** A step darker with every pixel. Daylight falls down without getting any darker. */
	private static void spread(byte[] light, IntArrayList[] shining, Object[] around, boolean falls) {
		for (int bright = BRIGHTEST; bright > 1; bright--) {
			IntArrayList now = shining[bright];
			for (int i = 0; i < now.size(); i++) {
				int at = now.getInt(i);
				if (light[at] != bright) {
					continue;
				}
				int x = at % WIDE;
				int y = at / (WIDE * WIDE);
				int z = at / WIDE % WIDE;
				for (Direction side : Direction.values()) {
					int nextX = x + side.getStepX();
					int nextY = y + side.getStepY();
					int nextZ = z + side.getStepZ();
					if (nextX < 0 || nextY < 0 || nextZ < 0 || nextX >= WIDE || nextY >= WIDE || nextZ >= WIDE) {
						continue;
					}
					int next = index(nextX, nextY, nextZ);
					int reaches = falls && side == Direction.DOWN && bright == BRIGHTEST ? bright : bright - 1;
					if (light[next] < reaches && isClear(around, nextX, nextY, nextZ)) {
						light[next] = (byte) reaches;
						shining[reaches].add(next);
					}
				}
			}
		}
	}

	/** @param shift how many blocks on from those lamps this is */
	private void add(byte[] other, BlockPos shift) {
		this.lamps = this.lamps == null ? new byte[RIM * RIM * RIM] : this.lamps;
		int fromX = SIZE - 1 + shift.getX() * SIZE;
		int fromY = SIZE - 1 + shift.getY() * SIZE;
		int fromZ = SIZE - 1 + shift.getZ() * SIZE;
		int at = 0;
		for (int y = fromY; y < fromY + RIM; y++) {
			for (int z = fromZ; z < fromZ + RIM; z++) {
				for (int x = fromX; x < fromX + RIM; x++, at++) {
					if (((x | y | z) >= 0) && x < WIDE && y < WIDE && z < WIDE) {
						this.lamps[at] = (byte) Math.max(this.lamps[at], other[index(x, y, z)]);
					}
				}
			}
		}
	}

	private static int index(int x, int y, int z) {
		return (y * WIDE + z) * WIDE + x;
	}

	private static boolean isClear(Object[] around, int x, int y, int z) {
		Object block = around[(y / SIZE * 3 + z / SIZE) * 3 + x / SIZE];
		return block instanceof PixelGrid grid ? !grid.pixel(x & 15, y & 15, z & 15).hidesOthers() : block == Boolean.FALSE;
	}

	/** Whether light gets into a pixel, counted from the corner of the block. The first ones next door count as well. */
	public boolean isOpen(int x, int y, int z) {
		return isClear(this.around, x + SIZE, y + SIZE, z + SIZE);
	}

	/** What little lamps give to a pixel, from 0 to 15, counted the same way. */
	public int lampsAt(int x, int y, int z) {
		return this.lamps == null ? 0 : this.lamps[((y + 1) * RIM + z + 1) * RIM + x + 1];
	}

	/** The daylight in a pixel, counted the same way. 0 when that is left to the game. */
	public int skyAt(int x, int y, int z) {
		return this.sky == null ? 0 : this.sky[((y + 1) * RIM + z + 1) * RIM + x + 1];
	}

	/** How bright it is where no little lamp shines. The game may have more than that, for all of the block. */
	public float ambientLamps() {
		return this.ambientLamps;
	}

	/** How bright it is where no daylight gets to. */
	public float ambientSky() {
		return this.ambientSky;
	}

	/**
	 * What there would be without any little lamps. That is not written down anywhere. But light gets brighter on the way
	 * to where it comes from, so a spot brighter than the little lamps around could make it shows that there is more.
	 */
	private static int fromElsewhere(BlockAndTintGetter level, BlockPos pos, int all) {
		Map<BlockPos, Integer> far = new HashMap<>();
		List<BlockPos> lamps = new ArrayList<>();
		ArrayDeque<BlockPos> next = new ArrayDeque<>();
		far.put(pos, 0);
		next.add(pos);
		while (!next.isEmpty()) {
			BlockPos at = next.remove();
			BlockState state = level.getBlockState(at);
			int steps = far.get(at);
			if (isLit(state)) {
				lamps.add(at);
			}
			if (steps == SEARCH || level.getBrightness(LightLayer.BLOCK, at) == 0) {
				continue;
			}
			for (Direction side : Direction.values()) {
				BlockPos beside = at.relative(side);
				if (!far.containsKey(beside) && letsThrough(level, at, state, side) && letsThrough(level, beside, level.getBlockState(beside), side.getOpposite())) {
					far.put(beside, steps + 1);
					next.add(beside);
				}
			}
		}
		if (lamps.isEmpty()) {
			return all;
		}
		int most = 0;
		for (Map.Entry<BlockPos, Integer> spot : far.entrySet()) {
			int bright = level.getBrightness(LightLayer.BLOCK, spot.getKey());
			if (bright - spot.getValue() > most
				&& lamps.stream().allMatch(lamp -> level.getBlockState(lamp).getValue(PixelBlock.LIGHT) - lamp.distManhattan(spot.getKey()) < bright)) {
				most = bright - spot.getValue();
			}
		}
		return most;
	}

	/** A big lamp is as solid as it likes, its light still comes out. */
	private static boolean letsThrough(BlockGetter level, BlockPos pos, BlockState state, Direction side) {
		if (state.getBlock() instanceof PixelBlock) {
			return !state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side));
		}
		return state.getLightEmission() > 0 || state.getLightBlock(level, pos) < BRIGHTEST;
	}
}
