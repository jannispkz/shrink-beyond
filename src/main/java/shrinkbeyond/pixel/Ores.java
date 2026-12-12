package shrinkbeyond.pixel;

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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;

/**
 * A block of ore is rock with ore in it. The flecks its texture shows are really ore, and so are some pixels inside.
 * Which texels are flecks was found in the game's own textures (see tools/Specks.java).
 */
public final class Ores {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String FILE = "/data/shrinkbeyond/ores.json";
	private static final int SIZE = PixelGrid.SIZE;
	private static final int CACHED = 32;

	private static final Map<Spot, BitSet> RECENT = new LinkedHashMap<>(CACHED, 0.75F, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<Spot, BitSet> eldest) {
			return this.size() > CACHED;
		}
	};

	private record Ore(Block rock, boolean[] flecks) {
	}

	private record Spot(BlockState state, long pos) {
	}

	/** Read the first time it is needed, which is when all blocks exist. */
	private static final class Data {
		static final Map<ResourceLocation, boolean[]> TEXTURES = new HashMap<>();
		static final Map<Block, Ore> BLOCKS = new HashMap<>();

		static {
			try (InputStream in = Ores.class.getResourceAsStream(FILE)) {
				JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
				json.getAsJsonObject("textures").entrySet().forEach(entry -> TEXTURES.put(ResourceLocation.parse(entry.getKey()), Pebbles.mask(entry.getValue())));
				json.getAsJsonObject("blocks").entrySet().forEach(entry -> {
					JsonObject ore = entry.getValue().getAsJsonObject();
					Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(entry.getKey()));
					Block rock = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(ore.get("host").getAsString()));
					boolean[] flecks = TEXTURES.get(ResourceLocation.parse(ore.get("texture").getAsString()));
					if (block != Blocks.AIR && rock != Blocks.AIR && flecks != null) {
						BLOCKS.put(block, new Ore(rock, flecks));
					}
				});
			} catch (IOException | RuntimeException exception) {
				LOGGER.error("Could not read the ores, so they will be ore all the way through", exception);
			}
		}
	}

	private Ores() {
	}

	/** Whether this is a block of ore. */
	public static boolean has(BlockState state) {
		return Data.BLOCKS.containsKey(state.getBlock());
	}

	/** The rock around the ore, or the block itself when it is not ore. */
	public static BlockState rock(BlockState state) {
		Ore ore = Data.BLOCKS.get(state.getBlock());
		return ore == null ? state : ore.rock().defaultBlockState();
	}

	/**
	 * The pixels of a whole block of ore that are ore. Those on the outside are where the texture has them. Inside there
	 * are as many as the texture has, in places no one can see.
	 */
	public static BitSet scatter(BlockState state, BlockPos pos) {
		Spot spot = new Spot(state, pos.asLong());
		synchronized (RECENT) {
			BitSet known = RECENT.get(spot);
			if (known != null) {
				return known;
			}
		}

		BitSet flecks = new BitSet(PixelGrid.VOLUME);
		Ore ore = Data.BLOCKS.get(state.getBlock());
		if (ore != null) {
			Pebbles.surface(flecks, ore.flecks(), ore.flecks(), ore.flecks(), 0, SIZE - 1, Pebbles.ALL_SIDES);
			Pebbles.inside(flecks, Pebbles.count(ore.flecks()), pos);
		}
		synchronized (RECENT) {
			RECENT.put(spot, flecks);
		}
		return flecks;
	}

	/** Whether this texel of a texture of ore is the rock around it. Texels are numbered row by row from the top left. */
	public static boolean isRock(ResourceLocation texture, int texel) {
		boolean[] flecks = Data.TEXTURES.get(texture);
		return flecks != null && !flecks[texel];
	}

	/** The texel of ore closest to this one. */
	public static int nearestFleck(ResourceLocation texture, int texel) {
		boolean[] flecks = Data.TEXTURES.get(texture);
		int nearest = texel;
		int distance = Integer.MAX_VALUE;
		for (int i = 0; flecks != null && i < flecks.length; i++) {
			int across = i % SIZE - texel % SIZE;
			int down = i / SIZE - texel / SIZE;
			if (flecks[i] && across * across + down * down < distance) {
				distance = across * across + down * down;
				nearest = i;
			}
		}
		return nearest;
	}
}
