package shrinkbeyond.depth;

import net.minecraft.world.item.DyeColor;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

/** Finds full blocks to build things out of that are not full blocks themselves. */
final class StandIn {
	/** Full blocks to pick a colour from, for things that have no full block of their own. */
	private static final Block[] COLOURS = {
		Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.BIRCH_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.MANGROVE_PLANKS, Blocks.CHERRY_PLANKS,
		Blocks.CRIMSON_PLANKS, Blocks.WARPED_PLANKS, Blocks.SMOOTH_STONE, Blocks.DEEPSLATE, Blocks.SMOOTH_SANDSTONE, Blocks.NETHERRACK,
		Blocks.MOSS_BLOCK, Blocks.SNOW_BLOCK, Blocks.PACKED_ICE, Blocks.CALCITE, Blocks.MUD,
		Blocks.CONCRETE.pick(DyeColor.WHITE), Blocks.CONCRETE.pick(DyeColor.ORANGE), Blocks.CONCRETE.pick(DyeColor.MAGENTA), Blocks.CONCRETE.pick(DyeColor.LIGHT_BLUE), Blocks.CONCRETE.pick(DyeColor.YELLOW),
		Blocks.CONCRETE.pick(DyeColor.LIME), Blocks.CONCRETE.pick(DyeColor.PINK), Blocks.CONCRETE.pick(DyeColor.GRAY), Blocks.CONCRETE.pick(DyeColor.LIGHT_GRAY), Blocks.CONCRETE.pick(DyeColor.CYAN),
		Blocks.CONCRETE.pick(DyeColor.PURPLE), Blocks.CONCRETE.pick(DyeColor.BLUE), Blocks.CONCRETE.pick(DyeColor.BROWN), Blocks.CONCRETE.pick(DyeColor.GREEN), Blocks.CONCRETE.pick(DyeColor.RED), Blocks.CONCRETE.pick(DyeColor.BLACK)
	};

	private static final String[] SHAPES = {"_stairs", "_slab", "_wall", "_fence_gate", "_fence", "_trapdoor", "_door", "_pressure_plate", "_button", "_pane"};
	private static final String[] FULL_BLOCKS = {"", "s", "_planks", "_block"};

	private static final Map<BlockState, BlockState> CACHE = new ConcurrentHashMap<>();

	private StandIn() {
	}

	/** The full block that looks most like this one. */
	static BlockState of(BlockState state) {
		return CACHE.computeIfAbsent(state, StandIn::find);
	}

	private static BlockState find(BlockState state) {
		if (state.is(Blocks.GRASS_BLOCK)) {
			return DepthBlocks.GRASS.get().defaultBlockState();
		}
		if (state.is(Blocks.CHERRY_LEAVES)) {
			return Blocks.WOOL.pick(DyeColor.PINK).defaultBlockState();
		}
		if (state.getBlock() instanceof LeavesBlock || state.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) == MapColor.PLANT) {
			return DepthBlocks.LEAF.get().defaultBlockState();
		}
		boolean full = !state.hasBlockEntity()
			&& state.getFluidState().isEmpty()
			&& state.getRenderShape() == RenderShape.MODEL
			&& Block.isShapeFullBlock(state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO))
			&& !state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
		if (full) {
			return state;
		}

		Identifier name = BuiltInRegistries.BLOCK.getKey(state.getBlock());
		for (String shape : SHAPES) {
			if (name.getPath().endsWith(shape)) {
				String base = name.getPath().substring(0, name.getPath().length() - shape.length());
				for (String ending : FULL_BLOCKS) {
					Block block = BuiltInRegistries.BLOCK.getOptional(name.withPath(base + ending)).orElse(null);
					if (block != null && Block.isShapeFullBlock(block.defaultBlockState().getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO))) {
						return block.defaultBlockState();
					}
				}
			}
		}

		// Torches and other small things do not show up on maps, and most of those are made of wood.
		if (state.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) == MapColor.NONE) {
			return Blocks.OAK_PLANKS.defaultBlockState();
		}
		int colour = state.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).col;
		Block best = Blocks.SMOOTH_STONE;
		int bestDistance = Integer.MAX_VALUE;
		for (Block block : COLOURS) {
			int other = block.defaultMapColor().col;
			int red = (colour >> 16 & 255) - (other >> 16 & 255);
			int green = (colour >> 8 & 255) - (other >> 8 & 255);
			int blue = (colour & 255) - (other & 255);
			int distance = red * red + green * green + blue * blue;
			if (distance < bestDistance) {
				bestDistance = distance;
				best = block;
			}
		}
		return best.defaultBlockState();
	}
}
