package shrinkbeyond.play;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.BlockFamilies;
import net.minecraft.data.BlockFamily;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraftforge.event.TagsUpdatedEvent;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.circuit.Working;
import shrinkbeyond.pixel.Ores;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.size.TinyOrbs;

/**
 * What tiny players get out of a block. It is what the block is made of rather than the block itself: logs and the walls
 * of a barrel give planks, an anvil gives iron, a fleck of iron ore raw iron. Every pixel gives one tiny piece.
 */
public final class Materials {
	/** A whole tiny item, counted in parts. */
	private static final long PIECE = 1_000_000_000L;
	/** Experience is counted in parts along with the items, under an item there is none of. */
	private static final Item EXPERIENCE = Items.AIR;
	private static final String SAVED = "shrinkbeyond:pieces";

	/**
	 * Blocks that are made of an item: storage blocks and things made of iron. Silk touch changes nothing about these, or
	 * every pixel of a storage block would be nine of what it is made of. Ores give what the game itself gives for them.
	 */
	private static final Map<Block, Item> ITEMS = new HashMap<>(Map.ofEntries(
		Map.entry(Blocks.IRON_BLOCK, Items.IRON_INGOT),
		Map.entry(Blocks.RAW_IRON_BLOCK, Items.RAW_IRON),
		Map.entry(Blocks.GOLD_BLOCK, Items.GOLD_INGOT),
		Map.entry(Blocks.RAW_GOLD_BLOCK, Items.RAW_GOLD),
		Map.entry(Blocks.COPPER_BLOCK.weathering().unaffected(), Items.COPPER_INGOT),
		Map.entry(Blocks.COPPER_BLOCK.waxed().unaffected(), Items.COPPER_INGOT),
		Map.entry(Blocks.RAW_COPPER_BLOCK, Items.RAW_COPPER),
		Map.entry(Blocks.NETHERITE_BLOCK, Items.NETHERITE_INGOT),
		Map.entry(Blocks.DIAMOND_BLOCK, Items.DIAMOND),
		Map.entry(Blocks.EMERALD_BLOCK, Items.EMERALD),
		Map.entry(Blocks.LAPIS_BLOCK, Items.LAPIS_LAZULI),
		Map.entry(Blocks.REDSTONE_BLOCK, Items.REDSTONE),
		Map.entry(Blocks.COAL_BLOCK, Items.COAL),
		Map.entry(Blocks.HAY_BLOCK, Items.WHEAT),
		Map.entry(Blocks.BONE_BLOCK, Items.BONE_MEAL),
		Map.entry(Blocks.SLIME_BLOCK, Items.SLIME_BALL),
		Map.entry(Blocks.RESIN_BLOCK, Items.RESIN_CLUMP),
		Map.entry(Blocks.DRIED_KELP_BLOCK, Items.DRIED_KELP),
		Map.entry(Blocks.ANVIL, Items.IRON_INGOT),
		Map.entry(Blocks.CHIPPED_ANVIL, Items.IRON_INGOT),
		Map.entry(Blocks.DAMAGED_ANVIL, Items.IRON_INGOT),
		Map.entry(Blocks.IRON_BARS, Items.IRON_INGOT),
		Map.entry(Blocks.CAULDRON, Items.IRON_INGOT),
		Map.entry(Blocks.FLOWER_POT, Items.BRICK)
	));

	static {
		Blocks.COPPER_BARS.forEach(bars -> ITEMS.put(bars, Items.COPPER_INGOT));
	}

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

	private Materials() {
	}

	static void register() {
		// Which planks a log is made of comes from the recipes, which change with the world and its data packs.
		TagsUpdatedEvent.BUS.addListener(event -> MADE_OF.clear());
	}

	/** Adds the tiny piece one natural pixel of this material gives to what a player is about to get. */
	static void gather(ServerPlayer player, ItemStack held, BlockPos pos, BlockState material, Map<Item, Long> parts) {
		ItemStack tool = TinyItem.grow(held);
		Item item = pieceOf(player.level(), pos, material, player, tool);
		if (item != null) {
			// Fortune does nothing for storage blocks and other things made of an item, as at normal size.
			double times = ITEMS.containsKey(material.getBlock())
				? 1.0
				: Fortune.times(player.level(), pos, madeOf(player.level(), material), player, tool, item);
			parts.merge(item, Math.round(PIECE * times), Long::sum);
		}
		experience(player.level(), pos, material, tool, parts);
	}

	/** Mining ore teaches as much as it does at normal size, shared over its flecks. Silk touch gets none. */
	private static void experience(ServerLevel level, BlockPos pos, BlockState material, ItemStack tool, Map<Item, Long> parts) {
		var enchantments = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		int fortune = EnchantmentHelper.getItemEnchantmentLevel(enchantments.getOrThrow(Enchantments.FORTUNE), tool);
		int silkTouch = EnchantmentHelper.getItemEnchantmentLevel(enchantments.getOrThrow(Enchantments.SILK_TOUCH), tool);
		int whole = material.getExpDrop(level, level.getRandom(), pos, fortune, silkTouch);
		if (whole > 0) {
			int pixels = Ores.has(material) ? Ores.scatter(material, pos).cardinality() : PixelGrid.VOLUME;
			parts.merge(EXPERIENCE, Math.round((double) PIECE * whole / Math.max(1, pixels)), Long::sum);
		}
	}

	/** The item a pixel of this is a tiny one of, or null when it gives nothing. */
	@Nullable
	static Item pieceOf(ServerLevel level, BlockPos pos, BlockState material, @Nullable Entity digger, ItemStack tool) {
		Item item = ITEMS.get(material.getBlock());
		if (item != null) {
			return item;
		}
		List<ItemStack> drops = Block.getDrops(madeOf(level, material), level, pos, null, digger, tool);
		return drops.isEmpty() ? null : drops.getFirst().getItem();
	}

	/** The item a block of this is nothing but a pile of, or null. */
	@Nullable
	static Item madeFrom(Block block) {
		return ITEMS.get(block);
	}

	/**
	 * How many little blocks it takes to mend one pixel of a big one. Where a block is worth less than the piece its pixel
	 * gives, it takes more than one, or digging and mending would make something out of nothing.
	 */
	static int perPixel(Block block) {
		if (block instanceof SlabBlock && Cut.FROM.containsKey(block)) {
			return 2;
		}
		// Six ingots make sixteen, and four blocks with two bricks make six fences.
		return block.defaultBlockState().is(BlockTags.BARS) ? 3 : block == Blocks.NETHER_BRICK_FENCE ? 2 : 1;
	}

	/** Adds the tiny piece of one pixel that is known to give this item. */
	static void add(Item item, Map<Item, Long> parts) {
		parts.merge(item, PIECE, Long::sum);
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
		return level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level)
			.map(recipe -> recipe.value().assemble(input).getItem())
			.map(item -> item instanceof BlockItem result ? result.getBlock() : null)
			.orElse(null);
	}

	/**
	 * A little block somebody built comes back as what they put there. What grows gives what the game gives for it, so a
	 * ripe crop gives its harvest and not just a seed, and dirt that got grown over is dirt again without silk touch.
	 */
	static List<ItemStack> ofBuilt(ServerLevel level, BlockPos pos, BlockState state, @Nullable Entity digger, ItemStack tool) {
		boolean grown = Working.isCrop(state) || state.is(Blocks.MELON) || state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT)
			|| LittlePlants.dropsAsTheGameDoes(state) || Pixels.below(state) != state;
		// A cake with a candle in it only gives the candle back, as at normal size.
		if (grown || state.getBlock() instanceof CandleCakeBlock) {
			BlockState broken = LittlePlants.broken(state);
			List<ItemStack> drops = Block.getDrops(broken, level, pos, null, digger, tool);
			if (broken != state) {
				// Tall grass and large ferns are two of the short ones, but never more than one seed.
				drops.forEach(stack -> stack.setCount(stack.is(broken.getBlock().asItem()) ? 2 : 1));
			}
			return drops.stream().map(TinyItem::shrink).toList();
		}
		// Banners, heads, pots and hives fall out by themselves, with what makes them what they are, see PixelKeepsakes.
		if (LittleKeepsakes.comesBackAsItWas(state)) {
			return List.of();
		}
		boolean upperHalf = state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER;
		// A cake that was dug into is eaten, see Cakes. Powder snow breaks into nothing, as it does at normal size, or
		// digging it would hand out buckets of it.
		// A shulker box falls out by itself, with what is in it, see LittleContainer.
		// Of a bed only the head gives it back, as at normal size.
		upperHalf |= state.getBlock() instanceof AbstractBedBlock && state.getValue(AbstractBedBlock.PART) == BedPart.FOOT;
		if (upperHalf || state.getBlock() instanceof CakeBlock || state.is(Blocks.POWDER_SNOW) || state.getBlock() instanceof ShulkerBoxBlock) {
			return List.of();
		}
		// A pot with something in it is two things, and has no item of its own.
		if (state.getBlock() instanceof FlowerPotBlock pot && pot.getPotted() != Blocks.AIR) {
			return List.of(TinyItem.shrink(new ItemStack(Blocks.FLOWER_POT)), TinyItem.shrink(new ItemStack(pot.getPotted())));
		}
		ItemStack stack = new ItemStack(state.getBlock(), LittleBlocks.itemsIn(state));
		// Stems and shoots are another item than they look. Water and the like are none.
		return stack.isEmpty() ? Block.getDrops(state, level, pos, null, digger, tool).stream().map(TinyItem::shrink).toList() : List.of(TinyItem.shrink(stack));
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
			long before = left.getLongOr(id, 0L);
			int pieces = (int) Math.max(0, (before + more) / PIECE);
			long after = before + more - pieces * PIECE;
			left.putLong(id, after);
			// Items are handed back when a dig is undone, but experience is spent by then. It is owed until it is dug up again.
			change.put(item, item == EXPERIENCE ? (Long) more : (Long) (after - before));
			if (item == EXPERIENCE) {
				if (pieces > 0) {
					TinyOrbs.award(player.level(), player.position(), pieces);
				}
			} else if (pieces > 0) {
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
			left.putLong(id, left.getLongOr(id, 0L) - amount);
		});
	}

	/** Kept with the player, also when they die. */
	private static CompoundTag leftOver(ServerPlayer player) {
		CompoundTag data = player.getPersistentData();
		CompoundTag kept = data.getCompoundOrEmpty(ServerPlayer.PERSISTED_NBT_TAG);
		data.put(ServerPlayer.PERSISTED_NBT_TAG, kept);
		CompoundTag left = kept.getCompoundOrEmpty(SAVED);
		kept.put(SAVED, left);
		return left;
	}
}
