package shrinkbeyond.play;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.client.DugIcons;
import shrinkbeyond.interact.Fixtures;
import shrinkbeyond.interact.Hideouts;
import shrinkbeyond.interact.Holes;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.pixel.Ores;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.size.TinySize;

/** A block somebody dug into, picked up as one item with all its holes. Putting it down puts back what was there. */
public final class DugBlock extends Item {
	private static final String HOLES = "holes";
	/** The holes in the upper half of a door. */
	private static final String UPPER = "upper";

	/**
	 * What was picked up.
	 *
	 * @param block what it was, air when it is only things tiny players built
	 * @param pixels all of its pixels, or for a chest, sign and the like only where the holes are
	 * @param into what it can be crafted back into, which for most is nothing, written as air
	 */
	public record Contents(BlockState block, CompoundTag pixels, Item into, int amount) {
		private static final Codec<Contents> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			BlockState.CODEC.fieldOf("block").forGetter(Contents::block),
			CompoundTag.CODEC.fieldOf("pixels").forGetter(Contents::pixels),
			BuiltInRegistries.ITEM.byNameCodec().optionalFieldOf("into", Items.AIR).forGetter(Contents::into),
			Codec.INT.optionalFieldOf("amount", 0).forGetter(Contents::amount)
		).apply(instance, Contents::new));
	}

	private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ShrinkBeyond.ID);
	private static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, ShrinkBeyond.ID);
	private static final DeferredRegister<RecipeSerializer<?>> RECIPES = DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, ShrinkBeyond.ID);

	public static final RegistryObject<DugBlock> ITEM = ITEMS.register("dug", DugBlock::new);
	private static final RegistryObject<DataComponentType<Contents>> CONTENTS = COMPONENTS.register(
		"dug", () -> DataComponentType.<Contents>builder()
			.persistent(Contents.CODEC)
			.networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(Contents.CODEC))
			.build()
	);
	private static final RegistryObject<SimpleCraftingRecipeSerializer<Uncrafting>> UNCRAFTING = RECIPES.register(
		"dug", () -> new SimpleCraftingRecipeSerializer<>(Uncrafting::new)
	);

	/** Whether the game is being asked what one without holes drops. */
	private static boolean asking;

	private DugBlock() {
		super(new Properties());
	}

	public static void register(IEventBus bus) {
		ITEMS.register(bus);
		COMPONENTS.register(bus);
		RECIPES.register(bus);
	}

	@Nullable
	public static Contents contents(ItemStack stack) {
		return stack.get(CONTENTS.get());
	}

	/** A block of pixels as one item. */
	static ItemStack of(ServerLevel level, BlockPos pos, BlockState block, PixelGrid grid, Map<Integer, LittleDetails> details) {
		PixelGrid kept = LittleStores.withoutBoxes(grid);
		if (kept.count() == 0) {
			// Nothing but boxes, which fell out.
			return ItemStack.EMPTY;
		}
		CompoundTag pixels = kept.save();
		LittleDetails.save(pixels, details, kept, level.registryAccess());
		return stack(level, block, pixels, block.isAir() ? 0.0F : left(block, grid.natural(), pos));
	}

	private static ItemStack stack(ServerLevel level, BlockState block, CompoundTag pixels, float left) {
		ItemStack crafted = craftedBack(level, block);
		int amount = (int) (crafted.getCount() * left);
		ItemStack stack = new ItemStack(ITEM.get());
		stack.set(CONTENTS.get(), new Contents(block, pixels, amount > 0 ? crafted.getItem() : Items.AIR, amount));
		return stack;
	}

	/** What the whole block can be crafted into on its own, such as nine ingots. */
	private static ItemStack craftedBack(ServerLevel level, BlockState block) {
		if (block.getBlock().asItem() == Items.AIR) {
			return ItemStack.EMPTY;
		}
		CraftingInput input = CraftingInput.of(1, 1, List.of(new ItemStack(block.getBlock())));
		return level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
			.map(recipe -> recipe.value().assemble(input, level.registryAccess()))
			.orElse(ItemStack.EMPTY);
	}

	/** Whether breaking the whole block with this would give that very block. */
	static boolean isItself(List<ItemStack> drops, BlockState block) {
		return drops.size() == 1 && drops.getFirst().is(block.getBlock().asItem());
	}

	/** All the pixels of this block before anything was taken out of it. */
	static PixelGrid whole(BlockState block, BlockPos pos) {
		PixelGrid hollow = TinyShapes.pixels(block);
		return hollow != null ? hollow : PixelGrid.of(block, TinyShapes.normal(block), pos);
	}

	/** How much of this block is still there, from 0 to 1. Of ore only the ore counts. */
	static float left(BlockState block, PixelGrid natural, BlockPos pos) {
		PixelGrid whole = whole(block, pos);
		if (Ores.has(block)) {
			return Math.min(1.0F, (float) natural.count(block) / Math.max(1, whole.count(block)));
		}
		int found = 0;
		for (Reference2IntMap.Entry<BlockState> part : whole.counts().reference2IntEntrySet()) {
			found += Math.min(natural.count(part.getKey()), part.getIntValue());
		}
		return (float) found / Math.max(1, whole.count());
	}

	/** What a chest, sign or the like with holes in it drops when it breaks. Returns null for everything else. */
	@Nullable
	public static List<ItemStack> remainsOf(BlockState state, LootParams.Builder params) {
		if (asking) {
			return null;
		}
		if (Fixtures.is(state)) {
			return remainsOfFixture(state, params);
		}
		BlockEntity entity = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
		BitSet dug = Shells.dug(entity);
		// A shulker box stays itself, since digging into it gives nothing.
		if (dug.isEmpty() || !Shells.isCarvable(state) || state.getBlock() instanceof ShulkerBoxBlock) {
			return null;
		}
		ServerLevel level = params.getLevel();
		BlockPos pos = BlockPos.containing(params.getParameter(LootContextParams.ORIGIN));
		List<ItemStack> usual = usual(state, params);
		if (isItself(usual, state)) {
			CompoundTag holes = new CompoundTag();
			holes.putIntArray(HOLES, dug.stream().toArray());
			BlockItemStateProperties kept = usual.getFirst().get(DataComponents.BLOCK_STATE);
			BlockState own = onItsOwn(state);
			// How much honey is in a hive, if it was taken carefully.
			ItemStack remains = stack(level, kept == null ? own : kept.apply(own), holes, 0.0F);
			// Its name, and the sherds of a pot.
			remains.applyComponents(usual.getFirst().getComponentsPatch());
			return List.of(remains);
		}
		PixelGrid walls = walls(state);
		long left = walls.count() - dug.stream().filter(walls::isFilled).count();
		return level.random.nextInt(walls.count()) < left ? usual : List.of();
	}

	/** What the game gives for it. */
	private static List<ItemStack> usual(BlockState state, LootParams.Builder params) {
		BlockPos pos = BlockPos.containing(params.getParameter(LootContextParams.ORIGIN));
		ItemStack tool = params.getOptionalParameter(LootContextParams.TOOL);
		asking = true;
		try {
			return Block.getDrops(
				state, params.getLevel(), pos, params.getOptionalParameter(LootContextParams.BLOCK_ENTITY),
				params.getOptionalParameter(LootContextParams.THIS_ENTITY), tool == null ? ItemStack.EMPTY : tool
			);
		} finally {
			asking = false;
		}
	}

	/** A lever, door, rail, cauldron or the like comes back as itself, with its holes. */
	@Nullable
	private static List<ItemStack> remainsOfFixture(BlockState state, LootParams.Builder params) {
		boolean door = state.getBlock() instanceof DoorBlock;
		// A door drops from its lower half.
		if (door && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) {
			return null;
		}
		ServerLevel level = params.getLevel();
		BlockPos pos = BlockPos.containing(params.getParameter(LootContextParams.ORIGIN));
		Holes.Dug lower = Holes.last(level, pos, state);
		Holes.Dug upper = door ? Holes.last(level, pos.above(), state) : null;
		if (lower == null && upper == null) {
			return null;
		}
		// A campfire only comes back whole with silk touch. Otherwise it gives its charcoal, as long as there are embers.
		if (state.getBlock() instanceof CampfireBlock) {
			List<ItemStack> usual = usual(state, params);
			if (!isItself(usual, state)) {
				return Fixtures.isBurntOut(state, lower.pixels()) ? List.of() : usual;
			}
		}
		CompoundTag holes = new CompoundTag();
		if (lower != null) {
			holes.putIntArray(HOLES, lower.pixels().stream().toArray());
		}
		if (upper != null) {
			holes.putIntArray(UPPER, upper.pixels().stream().toArray());
		}
		if (state.getBlock() instanceof FlowerPotBlock) {
			// The plant comes out of it as always.
			List<ItemStack> drops = new ArrayList<>(usual(state, params));
			drops.replaceAll(stack -> stack.is(Items.FLOWER_POT) ? stack(level, Blocks.FLOWER_POT.defaultBlockState(), holes, 0.0F) : stack);
			return drops;
		}
		// A cauldron comes out empty. Copper keeps how weathered it is.
		Block left = state.getBlock() instanceof AbstractCauldronBlock ? Blocks.CAULDRON : state.getBlock();
		return List.of(stack(level, left.defaultBlockState(), holes, 0.0F));
	}

	/** Without what came from where it stood. */
	private static BlockState onItsOwn(BlockState state) {
		if (state.hasProperty(BlockStateProperties.CHEST_TYPE)) {
			state = state.setValue(BlockStateProperties.CHEST_TYPE, ChestType.SINGLE);
		}
		if (state.hasProperty(BlockStateProperties.OPEN)) {
			state = state.setValue(BlockStateProperties.OPEN, false);
		}
		if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
			state = state.setValue(BlockStateProperties.WATERLOGGED, false);
		}
		if (state.hasProperty(BlockStateProperties.LEVEL_HONEY)) {
			state = state.setValue(BlockStateProperties.LEVEL_HONEY, 0);
		}
		return state;
	}

	private static PixelGrid walls(BlockState state) {
		return Shells.whole(state);
	}

	/** The pixels there are to see in this. Barrels and crafters are drawn as themselves, other hollow blocks only count. */
	public static PixelGrid pixels(Contents contents) {
		if (!Shells.isCarvable(contents.block())) {
			return PixelGrid.load(contents.pixels(), BuiltInRegistries.BLOCK.asLookup());
		}
		PixelGrid.Editor editor = PixelGrid.of(contents.block(), TinyShapes.of(contents.block())).edit();
		Shells.unpack(contents.pixels().getIntArray(HOLES)).stream().forEach(index -> editor.set(index, Pixel.AIR));
		return editor.build();
	}

	@Override
	public Component getName(ItemStack stack) {
		Contents contents = contents(stack);
		if (contents == null) {
			return super.getName(stack);
		}
		return contents.block().isAir()
			? Component.translatable("item.shrinkbeyond.dug.build")
			: Component.translatable("item.shrinkbeyond.dug.name", contents.block().getBlock().getName());
	}

	@Override
	public void initializeClient(Consumer<IClientItemExtensions> consumer) {
		consumer.accept(new DugIcons());
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Contents contents = contents(context.getItemInHand());
		if (contents == null) {
			return InteractionResult.PASS;
		}
		Player player = context.getPlayer();
		if (player != null && TinySize.isTiny(player)) {
			if (player instanceof ServerPlayer) {
				player.displayClientMessage(Component.translatable("message.shrinkbeyond.too_big_to_place"), true);
			}
			return InteractionResult.FAIL;
		}
		if (Fixtures.is(contents.block())) {
			return putBackFixture(context, contents);
		}
		BlockPlaceContext placing = new BlockPlaceContext(context);
		Level level = placing.getLevel();
		BlockPos pos = placing.getClickedPos();
		// Past the top of the world it would be gone.
		if (level.isOutsideBuildHeight(pos) || !placing.canPlace() || !(Shells.isCarvable(contents.block()) ? putBackHollow(level, pos, contents, context.getItemInHand()) : putBack(level, pos, contents))) {
			return InteractionResult.FAIL;
		}
		SoundType sound = pixels(contents).mainMaterial().getSoundType();
		level.playSound(player, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
		context.getItemInHand().consume(1, player);
		return InteractionResult.sidedSuccess(level.isClientSide);
	}

	/** Goes up the way a new one would, and its holes turn with it. */
	private static InteractionResult putBackFixture(UseOnContext context, Contents contents) {
		Block block = contents.block().getBlock();
		if (!(block.asItem() instanceof BlockItem item)) {
			return InteractionResult.FAIL;
		}
		Player player = context.getPlayer();
		BlockPlaceContext placing = new BlockPlaceContext(
			context.getLevel(), player, context.getHand(), new ItemStack(item),
			new BlockHitResult(context.getClickLocation(), context.getClickedFace(), context.getClickedPos(), context.isInside())
		);
		BlockPos pos = placing.getClickedPos();
		InteractionResult result = item.place(placing);
		if (!result.consumesAction()) {
			return InteractionResult.FAIL;
		}
		if (context.getLevel() instanceof ServerLevel level) {
			Holes.set(level, pos, block, Shells.unpack(contents.pixels().getIntArray(HOLES)));
			if (block instanceof DoorBlock) {
				Holes.set(level, pos.above(), block, Shells.unpack(contents.pixels().getIntArray(UPPER)));
			}
			Fixtures.update(level, pos, level.getBlockState(pos));
		}
		context.getItemInHand().consume(1, player);
		return result;
	}

	private static boolean putBack(Level level, BlockPos pos, Contents contents) {
		PixelGrid grid = pixels(contents);
		if (grid.count() == 0 || !level.isUnobstructed(null, grid.collision().move(pos.getX(), pos.getY(), pos.getZ()))) {
			return false;
		}
		Pixels.write(level, pos, grid);
		if (!level.isClientSide && level.getBlockEntity(pos) instanceof PixelBlockEntity pixels) {
			LittleDetails.load(contents.pixels(), pixels, level.registryAccess());
		}
		PixelBlockEntity.settle(level, pos);
		return true;
	}

	/** It goes down facing the way it did, since the holes are where they are. */
	private static boolean putBackHollow(Level level, BlockPos pos, Contents contents, ItemStack stack) {
		BlockState state = contents.block();
		if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
			state = state.setValue(BlockStateProperties.WATERLOGGED, level.getFluidState(pos).getType() == Fluids.WATER);
		}
		if (!state.canSurvive(level, pos) || !level.isUnobstructed(state, pos, CollisionContext.empty())) {
			return false;
		}
		level.setBlock(pos, state, Block.UPDATE_ALL);
		BlockEntity entity = level.getBlockEntity(pos);
		if (entity != null) {
			ItemStack whole = new ItemStack(state.getBlock());
			whole.applyComponents(stack.getComponentsPatch().forget(type -> type == CONTENTS.get()));
			entity.applyComponentsFromItemStack(whole);
			Hideouts.restore(level, entity, Shells.unpack(contents.pixels().getIntArray(HOLES)));
		}
		return true;
	}

	/** Crafts a holed block of iron, a log or the like into what is still in it. */
	private static final class Uncrafting extends CustomRecipe {
		Uncrafting(CraftingBookCategory category) {
			super(category);
		}

		@Override
		public boolean matches(CraftingInput input, Level level) {
			return !this.assemble(input, level.registryAccess()).isEmpty();
		}

		@Override
		public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
			if (input.ingredientCount() != 1) {
				return ItemStack.EMPTY;
			}
			for (ItemStack stack : input.items()) {
				Contents contents = contents(stack);
				// What somebody built in there would be gone.
				if (contents != null && contents.into() != Items.AIR && !pixels(contents).hasBuildings()) {
					return new ItemStack(contents.into(), contents.amount());
				}
			}
			return ItemStack.EMPTY;
		}

		@Override
		public boolean canCraftInDimensions(int width, int height) {
			return true;
		}

		@Override
		public RecipeSerializer<?> getSerializer() {
			return UNCRAFTING.get();
		}
	}
}
