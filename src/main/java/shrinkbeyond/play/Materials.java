package shrinkbeyond.play;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.BlockFamilies;
import net.minecraft.data.BlockFamily;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TagsUpdatedEvent;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.pixel.Ores;
import shrinkbeyond.pixel.PixelGrid;

/**
 * What tiny players get out of a block. It is what the block is made of rather than the block itself: logs and the walls
 * of a barrel give planks, an anvil gives iron. Pixels add up to tiny pieces. Most things give one for every 16 pixels,
 * and what is precious gives as much as went into the whole block, so nobody gets rich by being small.
 */
public final class Materials {
	/** A whole tiny item, counted in parts, so shares of one can add up. */
	private static final long PIECE = 1_000_000_000L;
	private static final int PIXELS_PER_PIECE = 16;
	private static final String SAVED = "shrinkbeyond:pieces";

	/** What a whole block holds: this many of the item for every so many blocks. */
	private record Worth(Item item, int amount, int blocks) {
		Worth(Item item, int amount) {
			this(item, amount, 1);
		}
	}

	/** Blocks that can be crafted back into the nine things they are made of. */
	private static final Map<Block, Item> STORAGE = Map.ofEntries(
		Map.entry(Blocks.IRON_BLOCK, Items.IRON_INGOT),
		Map.entry(Blocks.RAW_IRON_BLOCK, Items.IRON_INGOT),
		Map.entry(Blocks.GOLD_BLOCK, Items.GOLD_INGOT),
		Map.entry(Blocks.RAW_GOLD_BLOCK, Items.GOLD_INGOT),
		Map.entry(Blocks.COPPER_BLOCK, Items.COPPER_INGOT),
		Map.entry(Blocks.WAXED_COPPER_BLOCK, Items.COPPER_INGOT),
		Map.entry(Blocks.RAW_COPPER_BLOCK, Items.COPPER_INGOT),
		Map.entry(Blocks.NETHERITE_BLOCK, Items.NETHERITE_INGOT),
		Map.entry(Blocks.DIAMOND_BLOCK, Items.DIAMOND),
		Map.entry(Blocks.EMERALD_BLOCK, Items.EMERALD),
		Map.entry(Blocks.LAPIS_BLOCK, Items.LAPIS_LAZULI),
		Map.entry(Blocks.REDSTONE_BLOCK, Items.REDSTONE),
		Map.entry(Blocks.COAL_BLOCK, Items.COAL),
		Map.entry(Blocks.HAY_BLOCK, Items.WHEAT),
		Map.entry(Blocks.BONE_BLOCK, Items.BONE_MEAL),
		Map.entry(Blocks.SLIME_BLOCK, Items.SLIME_BALL),
		Map.entry(Blocks.DRIED_KELP_BLOCK, Items.DRIED_KELP)
	);

	/** Everything else that is precious. Ores give what they give at the least, with iron, gold and copper smelted. */
	private static final Map<Block, Worth> PRECIOUS = Map.ofEntries(
		Map.entry(Blocks.COAL_ORE, new Worth(Items.COAL, 1)),
		Map.entry(Blocks.DEEPSLATE_COAL_ORE, new Worth(Items.COAL, 1)),
		Map.entry(Blocks.IRON_ORE, new Worth(Items.IRON_INGOT, 1)),
		Map.entry(Blocks.DEEPSLATE_IRON_ORE, new Worth(Items.IRON_INGOT, 1)),
		Map.entry(Blocks.GOLD_ORE, new Worth(Items.GOLD_INGOT, 1)),
		Map.entry(Blocks.DEEPSLATE_GOLD_ORE, new Worth(Items.GOLD_INGOT, 1)),
		Map.entry(Blocks.COPPER_ORE, new Worth(Items.COPPER_INGOT, 2)),
		Map.entry(Blocks.DEEPSLATE_COPPER_ORE, new Worth(Items.COPPER_INGOT, 2)),
		Map.entry(Blocks.DIAMOND_ORE, new Worth(Items.DIAMOND, 1)),
		Map.entry(Blocks.DEEPSLATE_DIAMOND_ORE, new Worth(Items.DIAMOND, 1)),
		Map.entry(Blocks.EMERALD_ORE, new Worth(Items.EMERALD, 1)),
		Map.entry(Blocks.DEEPSLATE_EMERALD_ORE, new Worth(Items.EMERALD, 1)),
		Map.entry(Blocks.LAPIS_ORE, new Worth(Items.LAPIS_LAZULI, 4)),
		Map.entry(Blocks.DEEPSLATE_LAPIS_ORE, new Worth(Items.LAPIS_LAZULI, 4)),
		Map.entry(Blocks.REDSTONE_ORE, new Worth(Items.REDSTONE, 4)),
		Map.entry(Blocks.DEEPSLATE_REDSTONE_ORE, new Worth(Items.REDSTONE, 4)),
		Map.entry(Blocks.NETHER_GOLD_ORE, new Worth(Items.GOLD_NUGGET, 2)),
		Map.entry(Blocks.NETHER_QUARTZ_ORE, new Worth(Items.QUARTZ, 1)),
		Map.entry(Blocks.ANCIENT_DEBRIS, new Worth(Items.NETHERITE_SCRAP, 1)),
		Map.entry(Blocks.ANVIL, new Worth(Items.IRON_INGOT, 31)),
		Map.entry(Blocks.CHIPPED_ANVIL, new Worth(Items.IRON_INGOT, 31)),
		Map.entry(Blocks.DAMAGED_ANVIL, new Worth(Items.IRON_INGOT, 31)),
		// 6 ingots make 16 of these.
		Map.entry(Blocks.IRON_BARS, new Worth(Items.IRON_INGOT, 6, 16))
	);

	/** Which block stairs, slabs and the like are cut from. */
	private static final class Cut {
		static final Map<Block, Block> FROM = new HashMap<>();

		static {
			BlockFamilies.getAllFamilies().forEach(family -> family.getVariants().forEach((variant, block) -> {
				if (variant == BlockFamily.Variant.STAIRS || variant == BlockFamily.Variant.SLAB || variant == BlockFamily.Variant.WALL
					|| variant == BlockFamily.Variant.FENCE || variant == BlockFamily.Variant.CUSTOM_FENCE) {
					FROM.put(block, family.getBaseBlock());
				}
			}));
		}
	}

	private static final Map<Block, Block> MADE_OF = new ConcurrentHashMap<>();
	private static final Map<BlockState, Integer> PIXELS = new ConcurrentHashMap<>();

	private Materials() {
	}

	static void register() {
		// Which planks a log is made of comes from the recipes, which change with the world and its data packs.
		MinecraftForge.EVENT_BUS.addListener((TagsUpdatedEvent event) -> MADE_OF.clear());
	}

	/** Whether this is one of the blocks that is exactly as good as what it holds. */
	static boolean isStorage(ItemStack stack) {
		return stack.getItem() instanceof BlockItem item && STORAGE.containsKey(item.getBlock());
	}

	/** Adds what one natural pixel of this material is worth to the parts of items a player is about to get. */
	static void gather(ServerPlayer player, BlockPos pos, BlockState material, Map<Item, Long> parts) {
		Item stored = STORAGE.get(material.getBlock());
		Worth worth = stored != null ? new Worth(stored, 9) : PRECIOUS.get(material.getBlock());
		if (worth != null) {
			long whole = (long) worth.blocks() * pixelsIn(material, pos);
			// Rounded up, so that all of a block together really is all of what it holds.
			parts.merge(worth.item(), (PIECE * worth.amount() + whole - 1) / whole, Long::sum);
			return;
		}
		ServerLevel level = player.serverLevel();
		BlockState made = madeOf(level, material);
		List<ItemStack> drops = Block.getDrops(made, level, pos, null, player, TinyItem.grow(player.getMainHandItem()));
		if (!drops.isEmpty()) {
			parts.merge(drops.getFirst().getItem(), PIECE / PIXELS_PER_PIECE, Long::sum);
		}
	}

	/** How many pixels of its own a whole block of this has at this spot. */
	private static int pixelsIn(BlockState material, BlockPos pos) {
		int pixels = Ores.has(material)
			? Ores.scatter(material, pos).cardinality()
			: PIXELS.computeIfAbsent(material, state -> PixelGrid.of(state, TinyShapes.normal(state)).count());
		return Math.max(1, pixels);
	}

	/** The block this one is nothing but a shape or a rough form of. */
	private static BlockState madeOf(ServerLevel level, BlockState state) {
		Block made = MADE_OF.computeIfAbsent(state.getBlock(), block -> {
			if (state.is(BlockTags.LOGS) || state.is(BlockTags.BAMBOO_BLOCKS)) {
				Block planks = craftedFrom(level, block);
				if (planks != null) {
					return planks;
				}
			}
			return Cut.FROM.getOrDefault(block, block);
		});
		return made == state.getBlock() ? state : made.defaultBlockState();
	}

	/** What you get when you put just this block in a crafting grid. */
	@Nullable
	private static Block craftedFrom(ServerLevel level, Block block) {
		CraftingInput input = CraftingInput.of(1, 1, List.of(new ItemStack(block)));
		return level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
			.map(recipe -> recipe.value().assemble(input, level.registryAccess()).getItem())
			.map(item -> item instanceof BlockItem result ? result.getBlock() : null)
			.orElse(null);
	}

	/** A little block somebody built comes back as what they put there. */
	static ItemStack ofBuilt(BlockState state) {
		boolean upperHalf = state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER;
		// A cake that was dug into is eaten, see Cakes.
		if (upperHalf || state.getBlock() instanceof CakeBlock) {
			return ItemStack.EMPTY;
		}
		boolean twoSlabs = state.hasProperty(BlockStateProperties.SLAB_TYPE) && state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE;
		return TinyItem.shrink(new ItemStack(state.getBlock(), twoSlabs ? 2 : 1));
	}

	/**
	 * Adds parts of items to what a player has coming and returns the tiny items that are whole now.
	 *
	 * @param change filled with how much what is left over changed, to take it back with
	 */
	static List<ItemStack> collect(ServerPlayer player, Map<Item, Long> parts, Map<Item, Long> change) {
		CompoundTag left = leftOver(player);
		List<ItemStack> whole = new ArrayList<>();
		parts.forEach((item, more) -> {
			String id = BuiltInRegistries.ITEM.getKey(item).toString();
			long before = left.getLong(id);
			int pieces = (int) Math.max(0, (before + more) / PIECE);
			long after = before + more - pieces * PIECE;
			left.putLong(id, after);
			change.put(item, after - before);
			if (pieces > 0) {
				ItemStack stack = TinyItem.shrink(new ItemStack(item));
				stack.setCount(pieces);
				whole.add(stack);
			}
		});
		return whole;
	}

	/** Takes back a change. What is left over can be less than nothing then, which later digging makes up for. */
	static void takeBack(ServerPlayer player, Map<Item, Long> change) {
		CompoundTag left = leftOver(player);
		change.forEach((item, amount) -> {
			String id = BuiltInRegistries.ITEM.getKey(item).toString();
			left.putLong(id, left.getLong(id) - amount);
		});
	}

	/** Kept with the player, also when they die. */
	private static CompoundTag leftOver(ServerPlayer player) {
		CompoundTag data = player.getPersistentData();
		CompoundTag kept = data.getCompound(ServerPlayer.PERSISTED_NBT_TAG);
		data.put(ServerPlayer.PERSISTED_NBT_TAG, kept);
		CompoundTag left = kept.getCompound(SAVED);
		kept.put(SAVED, left);
		return left;
	}

	/**
	 * What a chest, sign or the like with holes in it drops when it breaks: tiny pieces of its walls, instead of itself.
	 * Returns null for everything else. Shulker boxes stay themselves, since digging into them gives nothing.
	 */
	@Nullable
	public static List<ItemStack> remainsOf(BlockState state, @Nullable BlockEntity entity) {
		if (!Shells.isCarvable(state) || Shells.dug(entity).isEmpty() || state.getBlock() instanceof ShulkerBoxBlock) {
			return null;
		}
		PixelGrid walls = PixelGrid.of(Shells.material(state), TinyShapes.of(state));
		long left = walls.count() - Shells.dug(entity).stream().filter(walls::isFilled).count();
		ItemStack pieces = TinyItem.shrink(new ItemStack(Shells.material(state).getBlock()));
		List<ItemStack> remains = new ArrayList<>();
		for (int count = (int) (left / PIXELS_PER_PIECE); count > 0; count -= pieces.getMaxStackSize()) {
			remains.add(pieces.copyWithCount(Math.min(count, pieces.getMaxStackSize())));
		}
		return remains;
	}
}
