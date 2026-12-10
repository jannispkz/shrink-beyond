package shrinkbeyond.pixel;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;

/**
 * Rock close to ore has a few flecks of that ore inside it, more the closer it is, so a tiny player digging through
 * can follow them to the ore. They appear when someone first digs into the block, and only inside, so it never changes
 * on the outside.
 */
public final class OreTrails {
	/** How far from ore, in blocks, there is still a fleck of it. */
	private static final int REACH = 4;
	private static final int MOST = 6;
	/** Flecks stay this far from the outside, in pixels. */
	private static final int DEEP = 2;

	private OreTrails() {
	}

	/** Puts the flecks in a block of rock that is about to be dug into for the first time. */
	public static void leave(Level level, BlockPos pos) {
		BlockState rock = level.getBlockState(pos);
		if (!isRock(rock)) {
			return;
		}
		Map<BlockState, Double> near = near(level, pos, rock);
		if (near.isEmpty()) {
			return;
		}

		PixelGrid grid = PixelGrid.of(rock, Shapes.block(), pos);
		PixelGrid.Editor editor = grid.edit().seeded();
		RandomSource random = RandomSource.create(pos.asLong());
		int left = MOST;
		for (Map.Entry<BlockState, Double> ore : near.entrySet()) {
			for (int count = Math.min(left, 5 - (int) Math.round(ore.getValue())); count > 0; ) {
				int index = PixelGrid.index(inside(random), inside(random), inside(random));
				if (grid.get(index) == rock) {
					editor.set(index, ore.getKey());
					count--;
					left--;
				}
			}
		}
		Pixels.write(level, pos, editor.build());
	}

	private static int inside(RandomSource random) {
		return DEEP + random.nextInt(PixelGrid.SIZE - 2 * DEEP);
	}

	private static boolean isRock(BlockState state) {
		return state.is(Blocks.STONE) || state.is(Blocks.DEEPSLATE) || state.is(Blocks.GRANITE) || state.is(Blocks.DIORITE)
			|| state.is(Blocks.ANDESITE) || state.is(Blocks.TUFF) || state.is(Blocks.NETHERRACK);
	}

	/** The kinds of ore around here, as they look in this rock, with how far the closest of each is. */
	private static Map<BlockState, Double> near(Level level, BlockPos pos, BlockState rock) {
		Map<BlockState, Double> near = new LinkedHashMap<>();
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		for (int x = -REACH; x <= REACH; x++) {
			for (int y = -REACH; y <= REACH; y++) {
				for (int z = -REACH; z <= REACH; z++) {
					double distance = Math.sqrt(x * x + y * y + z * z);
					at.setWithOffset(pos, x, y, z);
					if (distance > REACH + 0.4 || !level.isLoaded(at)) {
						continue;
					}
					BlockState ore = level.getBlockState(at);
					BlockState here = Ores.has(ore) ? in(rock, ore) : null;
					if (here != null) {
						near.merge(here, distance, Math::min);
					}
				}
			}
		}
		return near;
	}

	/** The same ore as it is found in this rock, or null when it never is. */
	private static BlockState in(BlockState rock, BlockState ore) {
		ResourceLocation id = BuiltInRegistries.BLOCK.getKey(ore.getBlock());
		boolean nether = id.getPath().startsWith("nether_");
		if (nether != rock.is(Blocks.NETHERRACK)) {
			return null;
		}
		if (nether) {
			return ore.getBlock().defaultBlockState();
		}
		String plain = id.getPath().replace("deepslate_", "");
		boolean deep = rock.is(Blocks.DEEPSLATE) || rock.is(Blocks.TUFF);
		Block found = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), deep ? "deepslate_" + plain : plain));
		return (found == Blocks.AIR ? ore.getBlock() : found).defaultBlockState();
	}
}
