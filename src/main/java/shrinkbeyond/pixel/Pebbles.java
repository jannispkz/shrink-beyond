package shrinkbeyond.pixel;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.BitSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.slf4j.Logger;

/**
 * The stones in earth. Every grey speck on the dirt of a block is a real stone, and so are the ones inside it. Which
 * texels of which texture are stones was found in the game's own textures (see tools/Specks.java), so no block is
 * listed by hand.
 */
public final class Pebbles {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String FILE = "/data/shrinkbeyond/pebbles.json";
	private static final int SIZE = PixelGrid.SIZE;
	private static final int TEXELS = SIZE * SIZE;
	private static final int CACHED = 32;
	static final int ALL_SIDES = 63;
	public static final BlockState STONE = Blocks.STONE.defaultBlockState();

	private static final Map<Spot, BitSet> RECENT = new LinkedHashMap<>(CACHED, 0.75F, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<Spot, BitSet> eldest) {
			return this.size() > CACHED;
		}
	};

	/** Where the pebbles are on each side of a block, as the texels of its textures. Null where there are none. */
	private record Sides(boolean[] up, boolean[] down, boolean[] side, boolean turns, int density) {
	}

	private record Spot(BlockState state, long pos, int open) {
	}

	/** Read the first time it is needed, which is when all blocks exist. */
	private static final class Data {
		static final Map<ResourceLocation, boolean[]> TEXTURES = new HashMap<>();
		static final Map<Block, Sides> BLOCKS = new HashMap<>();

		static {
			try (InputStream in = Pebbles.class.getResourceAsStream(FILE)) {
				JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
				json.getAsJsonObject("textures").entrySet().forEach(entry -> TEXTURES.put(ResourceLocation.parse(entry.getKey()), mask(entry.getValue())));
				json.getAsJsonObject("blocks").entrySet().forEach(entry -> {
					Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(entry.getKey()));
					if (block != Blocks.AIR) {
						JsonObject faces = entry.getValue().getAsJsonObject();
						boolean[] up = faces.has("up") ? mask(faces.get("up")) : null;
						boolean[] down = faces.has("down") ? mask(faces.get("down")) : null;
						boolean[] side = faces.has("side") ? mask(faces.get("side")) : null;
						int most = Math.max(count(up), Math.max(count(down), count(side)));
						BLOCKS.put(block, new Sides(up, down, side, faces.has("turns"), most));
					}
				});
			} catch (IOException | RuntimeException exception) {
				LOGGER.error("Could not read the pebbles, so there will be none", exception);
			}
		}
	}

	private Pebbles() {
	}

	static boolean[] mask(JsonElement list) {
		boolean[] mask = new boolean[TEXELS];
		list.getAsJsonArray().forEach(texel -> mask[texel.getAsInt()] = true);
		return mask;
	}

	static int count(boolean[] mask) {
		int count = 0;
		if (mask != null) {
			for (boolean texel : mask) {
				count += texel ? 1 : 0;
			}
		}
		return count;
	}

	/** Whether the earth of this block has stones in it. */
	public static boolean has(BlockState state) {
		return Data.BLOCKS.containsKey(state.getBlock());
	}

	/** Whether this texel of a texture is a stone in earth. The coordinates count in sixteenths of the texture. */
	public static boolean isPebble(ResourceLocation texture, int u, int v) {
		boolean[] mask = Data.TEXTURES.get(texture);
		return mask != null && mask[v * SIZE + u];
	}

	/** Whether any texture has pebbles in it. */
	public static boolean isPebbly(ResourceLocation texture) {
		return Data.TEXTURES.containsKey(texture);
	}

	/**
	 * The pixels of a whole block of earth that are stone. Those on the outside are where the texture has them, so the
	 * block looks the way it did before. Inside there are as many as the texture has, in places no one can see.
	 *
	 * @param open the sides that can be seen, one bit a direction
	 */
	static BitSet scatter(BlockState state, BlockPos pos, int open) {
		Sides sides = Data.BLOCKS.get(state.getBlock());
		if (sides == null) {
			return new BitSet();
		}
		Spot spot = new Spot(state, pos.asLong(), open);
		synchronized (RECENT) {
			BitSet known = RECENT.get(spot);
			if (known != null) {
				return known;
			}
		}

		BitSet stones = new BitSet(PixelGrid.VOLUME);
		// The grass on top is not earth, and snow covers the pebbles on the sides.
		boolean snowy = state.hasProperty(BlockStateProperties.SNOWY) && state.getValue(BlockStateProperties.SNOWY);
		int top = Pixels.below(state) != state ? SIZE - 2 : SIZE - 1;
		if (!snowy) {
			surface(stones, sides.up(), sides.down(), sides.side(), sides.turns() ? turns(state, pos) : 0, top, open);
		}
		inside(stones, sides.density(), pos);
		synchronized (RECENT) {
			RECENT.put(spot, stones);
		}
		return stones;
	}

	/** How many quarter turns the game gives the texture of the top and bottom of a block of earth at this spot. */
	static int turns(BlockState state, BlockPos pos) {
		return Math.abs((int) RandomSource.create(state.getSeed(pos)).nextLong()) % 4;
	}

	/** Specks inside a block, as many for its pixels as a texture has for its texels. */
	static void inside(BitSet specks, int texels, BlockPos pos) {
		int threshold = texels * (65536 / TEXELS);
		for (int y = 1; y < SIZE - 1; y++) {
			for (int z = 1; z < SIZE - 1; z++) {
				for (int x = 1; x < SIZE - 1; x++) {
					if (hash(pos.asLong(), PixelGrid.index(x, y, z)) < threshold) {
						specks.set(PixelGrid.index(x, y, z));
					}
				}
			}
		}
	}

	/** Marks the pixels on the outside of a block where the textures of its sides have specks. */
	static void surface(BitSet stones, boolean[] up, boolean[] down, boolean[] side, int turns, int top, int open) {
		if (side != null) {
			for (int y = 0; y <= top; y++) {
				for (int along = 0; along < SIZE; along++) {
					if (side[(SIZE - 1 - y) * SIZE + along]) {
						mark(stones, SIZE - 1 - along, y, 0, Direction.NORTH, open);
						mark(stones, along, y, SIZE - 1, Direction.SOUTH, open);
						mark(stones, SIZE - 1, y, SIZE - 1 - along, Direction.EAST, open);
						mark(stones, 0, y, along, Direction.WEST, open);
					}
				}
			}
		}
		for (int z = 0; z < SIZE; z++) {
			for (int x = 0; x < SIZE; x++) {
				// The texture is turned with the block, so what shows here was at another spot before.
				int fromX = x;
				int fromZ = z;
				for (int i = 0; i < turns; i++) {
					int next = fromZ;
					fromZ = SIZE - 1 - fromX;
					fromX = next;
				}
				if (top == SIZE - 1 && up != null && up[fromZ * SIZE + fromX]) {
					mark(stones, x, SIZE - 1, z, Direction.UP, open);
				}
				if (down != null && down[(SIZE - 1 - fromZ) * SIZE + fromX]) {
					mark(stones, x, 0, z, Direction.DOWN, open);
				}
			}
		}
	}

	/**
	 * At an edge of the block two sides may not agree on what a pixel is. Then only those that can be seen count, or what
	 * looks like earth would turn out to be a stone.
	 */
	private static void mark(BitSet stones, int x, int y, int z, Direction side, int open) {
		if ((open & 1 << side.ordinal()) != 0 || (open & sidesOf(x, y, z)) == 0) {
			stones.set(PixelGrid.index(x, y, z));
		}
	}

	private static int sidesOf(int x, int y, int z) {
		int sides = 0;
		for (Direction side : Direction.values()) {
			int at = side.getAxis().choose(x, y, z);
			if (at == (side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? SIZE - 1 : 0)) {
				sides |= 1 << side.ordinal();
			}
		}
		return sides;
	}

	private static int hash(long pos, int index) {
		long mixed = (pos + index * 0x9E3779B97F4A7C15L) * 0xBF58476D1CE4E5B9L;
		mixed ^= mixed >>> 31;
		mixed *= 0x94D049BB133111EBL;
		mixed ^= mixed >>> 29;
		return (int) (mixed & 0xFFFF);
	}
}
