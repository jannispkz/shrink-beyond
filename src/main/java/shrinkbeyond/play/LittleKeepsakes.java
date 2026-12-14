package shrinkbeyond.play;

import net.minecraft.network.chat.ResolutionContext;
import net.minecraft.util.Prediction;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.LecternMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Bees;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.CopperGolemStatueBlock;
import net.minecraft.world.level.block.DecoratedPotBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.ShelfBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.WallSkullBlock;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.saveddata.maps.MapBanner;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.circuit.Hidden;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.size.TinyVoices;

/**
 * Banners, mob heads, decorated pots, hives, lecterns and chiseled bookshelves made of a single pixel: how they are put
 * down and used, by the rules of the big ones.
 */
public final class LittleKeepsakes {
	private LittleKeepsakes() {
	}

	/** Banners, heads, pots, hives and statues come back as the very item they were, so there is only ever one of each. */
	public static boolean comesBackAsItWas(BlockState state) {
		Block block = state.getBlock();
		return block instanceof AbstractBannerBlock || block instanceof AbstractSkullBlock || block instanceof DecoratedPotBlock
			|| block instanceof BeehiveBlock || block instanceof CopperGolemStatueBlock;
	}

	/** Whether this has something of its own in {@link PixelKeepsakes}. */
	public static boolean keeps(BlockState state) {
		return comesBackAsItWas(state) || state.getBlock() instanceof LecternBlock;
	}

	public static boolean canBuild(BlockState state) {
		return keeps(state) || state.getBlock() instanceof ChiseledBookShelfBlock || state.getBlock() instanceof ShelfBlock;
	}

	/** Pots, bookshelves and shelves hold things like a container does, but have no screen. */
	public static boolean hasNoScreen(BlockState state) {
		return state.getBlock() instanceof DecoratedPotBlock || state.getBlock() instanceof ChiseledBookShelfBlock
			|| state.getBlock() instanceof ShelfBlock;
	}

	/** A normal hive with bees in it, or anything else with normal things inside, is too big to put down for someone tiny. */
	static boolean isTooBig(ItemStack stack) {
		Block block = Block.byItem(stack.getItem());
		return !TinyItem.isTiny(stack) && canBuild(block.defaultBlockState())
			&& (!stack.getOrDefault(DataComponents.BEES, Bees.EMPTY).bees().isEmpty()
				|| stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream().findAny().isPresent());
	}

	/** The first little banner in this block of pixels, as maps see banners, or null. */
	@Nullable
	public static MapBanner onMaps(BlockGetter level, BlockPos pos) {
		if (level.getBlockEntity(pos) instanceof PixelBlockEntity pixels && pixels.grid().hasKeepsakes()) {
			for (int i = 0; i < PixelGrid.VOLUME; i++) {
				if (pixels.grid().pixel(i).isBuilt() && pixels.grid().get(i).getBlock() instanceof AbstractBannerBlock banner) {
					Component name = pixels.keepsakes().shown(i).get(DataComponents.CUSTOM_NAME);
					return new MapBanner(pos, banner.getColor(), Optional.ofNullable(name));
				}
			}
		}
		return null;
	}

	// Placing

	/** How these are turned when someone places one, or null for the blocks that go by the usual rules. */
	@Nullable
	static BlockState turned(Block block, Player player, Direction face, PixelLevel pixels, BlockPos at) {
		boolean onWall = face.getAxis().isHorizontal();
		if (block instanceof BannerBlock) {
			return onWall
				? onWall(block, "_banner", "_wall_banner").defaultBlockState().setValue(WallBannerBlock.FACING, face)
				: block.defaultBlockState().setValue(BannerBlock.ROTATION, RotationSegment.convertToSegment(player.getYRot() + 180.0F));
		}
		if (block instanceof SkullBlock) {
			if (onWall) {
				Block hung = onWall(onWall(block, "_skull", "_wall_skull"), "_head", "_wall_head");
				return hung.defaultBlockState().setValue(WallSkullBlock.FACING, face);
			}
			return block.defaultBlockState().setValue(SkullBlock.ROTATION, RotationSegment.convertToSegment(player.getYRot()));
		}
		if (block instanceof DecoratedPotBlock) {
			// A pot keeps its front turned away from whoever put it down.
			return block.defaultBlockState()
				.setValue(BlockStateProperties.HORIZONTAL_FACING, player.getDirection())
				.setValue(BlockStateProperties.WATERLOGGED, Gardening.isScoopable(pixels.pixel(at)));
		}
		return null;
	}

	private static Block onWall(Block standing, String from, String to) {
		return BuiltInRegistries.BLOCK.getOptional(BuiltInRegistries.BLOCK.getKey(standing).withPath(path -> path.replace(from, to)))
			.orElse(standing);
	}

	/** A head held over a note block is put on it rather than playing it, as at normal size. */
	static boolean goesOnTop(Player player, BlockState state, Direction face) {
		return face == Direction.UP && state.getBlock() instanceof NoteBlock
			&& TinyItem.blockOf(player.getMainHandItem()) instanceof AbstractSkullBlock;
	}

	/** The patterns, name, sides or bees on the item go into the little one. */
	static void placed(Level level, PixelRegion region, ItemStack item) {
		if (level.isClientSide() || !(level.getBlockEntity(region.pos()) instanceof PixelBlockEntity pixels)) {
			return;
		}
		BlockState state = pixels.grid().get(region.corner());
		if (!comesBackAsItWas(state) || !pixels.grid().pixel(region.corner()).isBuilt()) {
			return;
		}
		PixelKeepsakes.Keepsake keepsake = pixels.keepsakes().at(region.corner(), state);
		keepsake.item = TinyItem.grow(item).copyWithCount(1);
		pixels.keepsakes().changed();
		BlockItemStateProperties saved = item.get(DataComponents.BLOCK_STATE);
		if ((state.getBlock() instanceof BeehiveBlock || state.getBlock() instanceof CopperGolemStatueBlock) && saved != null) {
			set(level, region, saved.apply(state));
		}
	}

	/** What happens to what is about to be dug: a tool shatters a pot, and in creative mode nothing comes of it. */
	static void digging(Player player, PixelLevel pixels, List<BlockPos> dug) {
		if (player.level().isClientSide()) {
			return;
		}
		ItemStack tool = TinyItem.grow(player.getMainHandItem());
		for (BlockPos at : dug) {
			BlockState state = pixels.pixel(at).state();
			if (!pixels.pixel(at).isBuilt() || !comesBackAsItWas(state)
				|| !(player.level().getBlockEntity(PixelLevel.blockOf(at)) instanceof PixelBlockEntity there)) {
				continue;
			}
			PixelKeepsakes.Keepsake keepsake = there.keepsakes().at(PixelGrid.index(at.getX() & 15, at.getY() & 15, at.getZ() & 15), state);
			// Silk touch takes a pot whole, whatever it is on.
			boolean silk = EnchantmentHelper.getItemEnchantmentLevel(
				player.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), tool) > 0;
			keepsake.shattered = state.getBlock() instanceof DecoratedPotBlock && !player.hasInfiniteMaterials()
				&& tool.is(ItemTags.BREAKS_DECORATED_POTS) && !silk;
			keepsake.forgotten = player.hasInfiniteMaterials() && keepsake.item.getOrDefault(DataComponents.BEES, Bees.EMPTY).bees().isEmpty();
		}
	}

	// Using

	/** Someone tiny clicks one, with or without something in hand. */
	static boolean use(Player player, InteractionHand hand, BlockHitResult hit, PixelRegion region, BlockState state) {
		if (state.getBlock() instanceof LecternBlock) {
			return useLectern(player, hand, region, state);
		}
		if (state.getBlock() instanceof DecoratedPotBlock) {
			return usePot(player, hand, region);
		}
		if (state.getBlock() instanceof ChiseledBookShelfBlock) {
			return useShelf(player, hand, hit, region, state);
		}
		if (state.getBlock() instanceof ShelfBlock) {
			return LittleShelves.use(player, hand, hit, region, state);
		}
		if (state.getBlock() instanceof CopperGolemStatueBlock) {
			return pose(player, hand, region, state);
		}
		return state.getBlock() instanceof BeehiveBlock && useHive(player, hand, region, state);
	}

	private static boolean set(Level level, PixelRegion region, BlockState state) {
		PixelLevel pixels = new PixelLevel(level);
		pixels.set(region.first(), Pixel.built(state));
		pixels.updateNeighbours();
		return pixels.write();
	}

	static void sound(Level level, PixelRegion region, SoundEvent sound, float pitch) {
		Vec3 at = region.box().getCenter();
		TinyVoices.little(level, null, at, sound, SoundSource.BLOCKS, 1.0F, pitch);
	}

	// Lecterns

	private static boolean useLectern(Player player, InteractionHand hand, PixelRegion region, BlockState state) {
		ItemStack held = player.getItemInHand(hand);
		boolean book = TinyItem.isTiny(held) && TinyItem.grow(held).is(ItemTags.LECTERN_BOOKS);
		if (!state.getValue(LecternBlock.HAS_BOOK)) {
			if (!book) {
				return false;
			}
		} else if (hand != InteractionHand.MAIN_HAND) {
			return false;
		}
		if (!(player instanceof ServerPlayer reader) || !(player.level().getBlockEntity(region.pos()) instanceof PixelBlockEntity pixels)) {
			return true;
		}
		PixelKeepsakes.Keepsake keepsake = pixels.keepsakes().at(region.corner(), state);
		if (!state.getValue(LecternBlock.HAS_BOOK)) {
			if (!set(player.level(), region, state.setValue(LecternBlock.HAS_BOOK, true))) {
				return true;
			}
			ItemStack put = held.consumeAndReturn(1, player);
			WrittenBookContent.resolveForItem(put, ResolutionContext.create(reader.createCommandSourceStack()), reader.registryAccess());
			keepsake.item = put;
			keepsake.page = 0;
			pixels.keepsakes().changed();
			sound(player.level(), region, SoundEvents.BOOK_PUT, 1.0F);
			Circuits.contentsChanged(pixels, region.corner());
		} else if (keepsake.item.isEmpty()) {
			// Only a lectern that was carried off in a dug block says it has a book that is not there.
			set(player.level(), region, state.setValue(LecternBlock.HAS_BOOK, false));
		} else {
			read(reader, pixels, region);
		}
		return true;
	}

	private static void read(ServerPlayer player, PixelBlockEntity pixels, PixelRegion region) {
		SimpleContainer lectern = new SimpleContainer(1) {
			@Override
			public ItemStack getItem(int slot) {
				PixelKeepsakes.Keepsake keepsake = lecternAt(pixels, region);
				return keepsake == null ? ItemStack.EMPTY : keepsake.item;
			}

			@Override
			public ItemStack removeItemNoUpdate(int slot) {
				PixelKeepsakes.Keepsake keepsake = lecternAt(pixels, region);
				if (keepsake == null) {
					return ItemStack.EMPTY;
				}
				ItemStack taken = keepsake.item;
				keepsake.item = ItemStack.EMPTY;
				keepsake.page = 0;
				pixels.keepsakes().changed();
				set(player.level(), region, pixels.grid().get(region.corner()).setValue(LecternBlock.HAS_BOOK, false));
				Circuits.contentsChanged(pixels, region.corner());
				return taken;
			}
		};
		ContainerData page = new ContainerData() {
			@Override
			public int get(int id) {
				PixelKeepsakes.Keepsake keepsake = lecternAt(pixels, region);
				return keepsake == null ? 0 : keepsake.page;
			}

			@Override
			public void set(int id, int value) {
				turnTo(pixels, region, value);
			}

			@Override
			public int getCount() {
				return 1;
			}
		};
		player.openMenu(new SimpleMenuProvider((id, inventory, opener) -> new LecternMenu(id, lectern, page) {
			@Override
			public boolean stillValid(Player user) {
				PixelKeepsakes.Keepsake keepsake = lecternAt(pixels, region);
				return keepsake != null && !keepsake.item.isEmpty() && PixelActions.canReach(user, region);
			}
		}, Component.translatable("container.lectern")));
		player.awardStat(Stats.INTERACT_WITH_LECTERN);
	}

	@Nullable
	private static PixelKeepsakes.Keepsake lecternAt(PixelBlockEntity pixels, PixelRegion region) {
		BlockState state = pixels.grid().get(region.corner());
		return !pixels.isRemoved() && state.getBlock() instanceof LecternBlock ? pixels.keepsakes().at(region.corner(), state) : null;
	}

	private static int pages(ItemStack book) {
		WrittenBookContent written = book.get(DataComponents.WRITTEN_BOOK_CONTENT);
		if (written != null) {
			return written.pages().size();
		}
		WritableBookContent writable = book.get(DataComponents.WRITABLE_BOOK_CONTENT);
		return writable == null ? 0 : writable.pages().size();
	}

	/** Turning a page makes a little lectern give its pulse of power. */
	private static void turnTo(PixelBlockEntity pixels, PixelRegion region, int page) {
		PixelKeepsakes.Keepsake keepsake = lecternAt(pixels, region);
		if (keepsake == null || !(pixels.getLevel() instanceof ServerLevel level)) {
			return;
		}
		int to = Math.clamp(page, 0, Math.max(0, pages(keepsake.item) - 1));
		if (to == keepsake.page) {
			return;
		}
		keepsake.page = to;
		pixels.keepsakes().changed();
		sound(level, region, SoundEvents.BOOK_PAGE_TURN.value(), 1.0F);
		ServerLevel hidden = Circuits.ready(level, region.pos(), region.corner());
		if (hidden != null) {
			BlockPos at = Hidden.of(level.dimension(), region.pos(), region.corner());
			if (hidden.getBlockState(at).getBlock() instanceof LecternBlock) {
				LecternBlock.signalPageChange(hidden, at, hidden.getBlockState(at));
			}
		}
		Circuits.contentsChanged(pixels, region.corner());
	}

	// Pots

	/** Takes one tiny thing at a time, and only more of what is already in it. There is no getting it out but breaking it. */
	private static boolean usePot(Player player, InteractionHand hand, PixelRegion region) {
		if (hand != InteractionHand.MAIN_HAND) {
			return false;
		}
		if (player.level() instanceof ServerLevel level && level.getBlockEntity(region.pos()) instanceof PixelBlockEntity pixels) {
			ItemStack held = player.getItemInHand(hand);
			LittleContainer inside = pixels.container(region.corner());
			ItemStack there = inside.getItem(0);
			if (TinyItem.isTiny(held) && (there.isEmpty() || ItemStack.isSameItemSameComponents(there, held) && there.getCount() < there.getMaxStackSize())) {
				player.awardStat(Stats.ITEM_USED.get(held.getItem()));
				ItemStack one = held.consumeAndReturn(1, player);
				if (there.isEmpty()) {
					inside.setItem(0, one);
				} else {
					there.grow(1);
					inside.setChanged();
				}
				sound(level, region, SoundEvents.DECORATED_POT_INSERT, 0.7F + 0.5F * inside.getItem(0).getCount() / inside.getItem(0).getMaxStackSize());
			} else {
				sound(level, region, SoundEvents.DECORATED_POT_INSERT_FAIL, 1.0F);
			}
		}
		return true;
	}

	// Chiseled bookshelves

	/** The slot that was clicked, or -1 when it was not the front. */
	private static int slot(BlockHitResult hit, PixelRegion region, BlockState state) {
		Direction face = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
		if (hit.getDirection() != face) {
			return -1;
		}
		Vec3 in = hit.getLocation().scale(PixelGrid.SIZE).subtract(Vec3.atLowerCornerOf(region.first()));
		double along = switch (face) {
			case NORTH -> 1.0 - in.x;
			case SOUTH -> in.x;
			case WEST -> in.z;
			default -> 1.0 - in.z;
		};
		return (in.y >= 0.5 ? 0 : 3) + (along < 0.375 ? 0 : along < 0.6875 ? 1 : 2);
	}

	private static boolean useShelf(Player player, InteractionHand hand, BlockHitResult hit, PixelRegion region, BlockState state) {
		int slot = slot(hit, region, state);
		if (slot < 0) {
			return false;
		}
		boolean taken = state.getValue(ChiseledBookShelfBlock.SLOT_OCCUPIED_PROPERTIES.get(slot));
		ItemStack held = player.getItemInHand(hand);
		boolean book = TinyItem.isTiny(held) && TinyItem.grow(held).is(ItemTags.BOOKSHELF_BOOKS);
		if ((taken || !book) && hand != InteractionHand.MAIN_HAND) {
			return false;
		}
		if (!(player.level() instanceof ServerLevel level) || !(level.getBlockEntity(region.pos()) instanceof PixelBlockEntity pixels)) {
			return true;
		}
		LittleContainer inside = pixels.container(region.corner());
		ItemStack there = inside.getItem(slot);
		if (there.isEmpty() && book) {
			boolean enchanted = TinyItem.grow(held).is(Items.ENCHANTED_BOOK);
			player.awardStat(Stats.ITEM_USED.get(held.getItem()));
			inside.setItem(slot, held.consumeAndReturn(1, player));
			sound(level, region, enchanted ? SoundEvents.CHISELED_BOOKSHELF_INSERT_ENCHANTED : SoundEvents.CHISELED_BOOKSHELF_INSERT, 1.0F);
		} else if (!there.isEmpty() && hand == InteractionHand.MAIN_HAND) {
			boolean enchanted = TinyItem.grow(there).is(Items.ENCHANTED_BOOK);
			ItemStack out = inside.removeItem(slot, 1);
			inside.setChanged();
			if (!player.getInventory().add(out)) {
				player.drop(out, false, Prediction.SERVER_ONLY);
			}
			sound(level, region, enchanted ? SoundEvents.CHISELED_BOOKSHELF_PICKUP_ENCHANTED : SoundEvents.CHISELED_BOOKSHELF_PICKUP, 1.0F);
		}
		tickShelf(level, region, state, inside);
		return true;
	}

	/** The books show where they are, however they got there. */
	public static void tickShelf(ServerLevel level, PixelRegion region, BlockState state, LittleContainer inside) {
		BlockState shown = state;
		for (int slot = 0; slot < inside.getContainerSize(); slot++) {
			shown = shown.setValue(ChiseledBookShelfBlock.SLOT_OCCUPIED_PROPERTIES.get(slot), !inside.getItem(slot).isEmpty());
		}
		if (shown != state) {
			set(level, region, shown);
		}
	}

	// Copper golem statues

	/** Anything but what scrapes or waxes it makes a statue stand differently. */
	private static boolean pose(Player player, InteractionHand hand, PixelRegion region, BlockState state) {
		ItemStack held = TinyItem.grow(player.getItemInHand(hand));
		if (held.is(ItemTags.AXES) || state.getBlock() instanceof WeatheringCopper && held.is(Items.HONEYCOMB)) {
			return false;
		}
		if (!(player.level() instanceof ServerLevel level) || !(level.getBlockEntity(region.pos()) instanceof PixelBlockEntity pixels)) {
			return true;
		}
		CopperGolemStatueBlock.Pose next = state.getValue(CopperGolemStatueBlock.POSE).getNextPose();
		if (set(level, region, state.setValue(CopperGolemStatueBlock.POSE, next))) {
			ItemStack statue = pixels.keepsakes().at(region.corner(), pixels.grid().get(region.corner())).item;
			statue.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(CopperGolemStatueBlock.POSE, next));
			pixels.keepsakes().changed();
			sound(level, region, SoundEvents.COPPER_GOLEM_BECOME_STATUE, 1.0F);
			Circuits.hear(level, region.box().getCenter(), GameEvent.BLOCK_CHANGE, GameEvent.Context.of(player));
			Circuits.contentsChanged(pixels, region.corner());
		}
		return true;
	}

	// Hives

	/**
	 * No bee fits into a little hive, so there is only honey in one that was put down with it. A tiny bottle or tiny
	 * shears take it out.
	 */
	private static boolean useHive(Player player, InteractionHand hand, PixelRegion region, BlockState state) {
		ItemStack held = player.getItemInHand(hand);
		if (!TinyItem.isTiny(held) || state.getValue(BeehiveBlock.HONEY_LEVEL) < BeehiveBlock.MAX_HONEY_LEVELS) {
			return false;
		}
		boolean bottle = TinyItem.grow(held).is(Items.GLASS_BOTTLE);
		if (!bottle && !TinyItem.grow(held).canPerformAction(ToolActions.SHEARS_HARVEST)) {
			return false;
		}
		if (!(player.level() instanceof ServerLevel level) || !(level.getBlockEntity(region.pos()) instanceof PixelBlockEntity pixels)) {
			return true;
		}
		if (!set(level, region, state.setValue(BeehiveBlock.HONEY_LEVEL, 0))) {
			return true;
		}
		sound(level, region, bottle ? SoundEvents.BOTTLE_FILL : SoundEvents.BEEHIVE_SHEAR, 1.0F);
		if (bottle) {
			player.setItemInHand(hand, ItemUtils.createFilledResult(held, player, TinyItem.shrink(new ItemStack(Items.HONEY_BOTTLE))));
		} else {
			PixelActions.dropTiny(level, region.box().getCenter(), new ItemStack(Items.HONEYCOMB, 3));
			held.hurtAndBreak(1, player, hand.asEquipmentSlot());
		}
		ItemStack hive = pixels.keepsakes().at(region.corner(), state).item;
		hive.set(DataComponents.BLOCK_STATE, hive.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY).with(BeehiveBlock.HONEY_LEVEL, 0));
		pixels.keepsakes().changed();
		Circuits.contentsChanged(pixels, region.corner());
		return true;
	}

	// Redstone

	/** What a comparator that looks this way reads from the one at this pixel, or null when this is none of them. */
	@Nullable
	static Integer signal(PixelBlockEntity pixels, int index, Direction way) {
		if (!pixels.grid().pixel(index).isBuilt()) {
			return null;
		}
		BlockState state = pixels.grid().get(index);
		if (state.getBlock() instanceof BeehiveBlock) {
			return state.getValue(BeehiveBlock.HONEY_LEVEL);
		}
		if (state.getBlock() instanceof LecternBlock) {
			PixelKeepsakes.Keepsake keepsake = pixels.keepsakes().at(index, state);
			if (keepsake.item.isEmpty()) {
				return 0;
			}
			int pages = pages(keepsake.item);
			float read = pages > 1 ? keepsake.page / (pages - 1.0F) : 1.0F;
			return (int) (read * 14.0F) + 1;
		}
		if (state.getBlock() instanceof CopperGolemStatueBlock) {
			return state.getValue(CopperGolemStatueBlock.POSE).ordinal() + 1;
		}
		if (state.getBlock() instanceof ShelfBlock) {
			// Only from behind.
			return state.getValue(ShelfBlock.FACING) == way ? LittleShelves.signal(pixels.container(index)) : 0;
		}
		return hasNoScreen(state) ? LittleDecor.signal(pixels.getLevel(), pixels.container(index)) : null;
	}

	/** The mob whose head sits on a little note block, given the spot above it in the hidden world. Null when none. */
	@Nullable
	public static NoteBlockInstrument headAt(BlockPos hidden) {
		Hidden.Owner owner = Hidden.owner(hidden);
		ServerLevel level = owner == null ? null : ServerLifecycleHooks.getCurrentServer().getLevel(owner.world());
		if (level == null || !level.isLoaded(owner.block()) || !(level.getBlockEntity(owner.block()) instanceof PixelBlockEntity pixels)) {
			return null;
		}
		BlockState state = pixels.grid().get(Hidden.index(hidden));
		return state.getBlock() instanceof AbstractSkullBlock ? state.instrument() : null;
	}
}
