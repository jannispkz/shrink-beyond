package shrinkbeyond.play;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.ShelfBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.circuit.Hidden;
import shrinkbeyond.little.LittleCart;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;

/**
 * How big blocks and the little things in a block of pixels right next to them deal with each other. A big hopper,
 * dropper or comparator reaches whatever little holds items against that side of the block, and little comparators and
 * observers see the big block next to them.
 */
public final class BigNeighbours {
	private static final int LAST = PixelGrid.SIZE - 1;

	private BigNeighbours() {
	}

	/** The pixel this far in from a side of a block. */
	private static int onSide(Direction side, int depth, int a, int b) {
		int along = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? LAST - depth : depth;
		return switch (side.getAxis()) {
			case X -> PixelGrid.index(along, a, b);
			case Y -> PixelGrid.index(a, along, b);
			case Z -> PixelGrid.index(a, b, along);
		};
	}

	/** Everything little that holds items and touches this side, carts with a chest or hopper only when asked for. */
	private static List<LittleMachines.Store> stores(PixelBlockEntity pixels, Direction side, boolean carts) {
		List<LittleMachines.Store> stores = new ArrayList<>();
		boolean rails = false;
		for (int a = 0; a < PixelGrid.SIZE; a++) {
			for (int b = 0; b < PixelGrid.SIZE; b++) {
				int index = onSide(side, 0, a, b);
				LittleMachines.Store store = LittleMachines.built(pixels, index);
				if (store != null) {
					stores.add(store);
				}
				rails |= pixels.grid().get(index).getBlock() instanceof BaseRailBlock;
			}
		}
		if (rails && carts) {
			BlockPos pos = pixels.getBlockPos();
			AABB block = new AABB(pos);
			double depth = 1.0 - 1.0 / PixelGrid.SIZE;
			AABB layer = block.contract(side.getStepX() * -depth, side.getStepY() * -depth, side.getStepZ() * -depth);
			for (LittleCart cart : pixels.getLevel().getEntitiesOfClass(LittleCart.class, layer, cart -> cart.isAlive() && cart.container() != null)) {
				if (layer.contains(cart.position().add(0.0, 1.0E-4, 0.0))) {
					stores.add(LittleMachines.Store.in(cart));
				}
			}
		}
		return stores;
	}

	// Big hoppers and droppers

	/**
	 * Lets hoppers, droppers and anything else that moves items put tiny things into what is little on that side, and
	 * hoppers underneath take them out. Null when there is nothing of the kind, so that it is as before.
	 */
	@Nullable
	public static <T> LazyOptional<T> capability(PixelBlockEntity pixels, Capability<T> capability, @Nullable Direction side) {
		Level level = pixels.getLevel();
		if (capability != ForgeCapabilities.ITEM_HANDLER || side == null || level == null || level.isClientSide() || pixels.isRemoved()) {
			return null;
		}
		Face handler = new Face(pixels, side);
		if (handler.stores().isEmpty()) {
			return null;
		}
		return ForgeCapabilities.ITEM_HANDLER.orEmpty(capability, LazyOptional.of(() -> handler));
	}

	/** Whether a hopper under this block finds anything to take out of it. */
	public static boolean hasSomethingForBelow(PixelBlockEntity pixels) {
		for (LittleMachines.Store store : stores(pixels, Direction.DOWN, true)) {
			Container container = store.container();
			for (int slot = 0; slot < container.getContainerSize(); slot++) {
				ItemStack stack = container.getItem(slot);
				if (TinyItem.isTiny(stack) && LittleMachines.canTake(store, slot, stack)) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * The slots of everything little against one side, one after the other. Pipes may hold on to it for as long as they
	 * like, so it keeps looking what is there.
	 */
	private static final class Face implements IItemHandler {
		private final PixelBlockEntity pixels;
		private final Direction side;
		/** The way things move that go in. */
		private final Direction movement;
		private List<LittleMachines.Store> stores = List.of();
		/** What it found them in, and when. */
		@Nullable
		private PixelGrid seen;
		private long looked;

		private Face(PixelBlockEntity pixels, Direction side) {
			this.pixels = pixels;
			this.side = side;
			this.movement = side.getOpposite();
		}

		private List<LittleMachines.Store> stores() {
			Level level = this.pixels.getLevel();
			if (level == null || this.pixels.isRemoved()) {
				return List.of();
			}
			if (this.seen != this.pixels.grid() || this.looked != level.getGameTime() || this.stores.stream().anyMatch(LittleMachines.Store::isGone)) {
				this.seen = this.pixels.grid();
				this.looked = level.getGameTime();
				this.stores = BigNeighbours.stores(this.pixels, this.side, true);
			}
			return this.stores;
		}

		private record Spot(LittleMachines.Store store, int slot) {
			ItemStack stack() {
				return this.store.container().getItem(this.slot);
			}
		}

		/** Null for a slot that was there a moment ago. */
		@Nullable
		private Spot spot(int index) {
			for (LittleMachines.Store store : this.stores()) {
				if (index < store.container().getContainerSize()) {
					return new Spot(store, index);
				}
				index -= store.container().getContainerSize();
			}
			return null;
		}

		@Override
		public int getSlots() {
			return this.stores().stream().mapToInt(store -> store.container().getContainerSize()).sum();
		}

		@Override
		public ItemStack getStackInSlot(int slot) {
			Spot spot = this.spot(slot);
			return spot == null ? ItemStack.EMPTY : spot.stack();
		}

		@Override
		public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
			Spot spot = this.spot(slot);
			if (spot == null || stack.isEmpty() || !this.isItemValid(slot, stack)) {
				return stack;
			}
			ItemStack there = spot.stack();
			boolean bucket = spot.store().kind() == LittleMachines.Kind.FURNACE && TinyFurnace.isTinyBucket(stack);
			int limit = bucket ? 1 : Math.min(stack.getMaxStackSize(), spot.store().container().getMaxStackSize());
			if (!there.isEmpty() && !ItemStack.isSameItemSameComponents(there, stack)) {
				return stack;
			}
			int share = spot.store().container() instanceof LittleContainer container ? container.share(spot.slot(), stack) : stack.getCount();
			int fits = Math.min(share, limit - there.getCount());
			if (fits <= 0) {
				return stack;
			}
			if (!simulate) {
				if (there.isEmpty()) {
					spot.store().container().setItem(spot.slot(), stack.copyWithCount(fits));
				} else {
					there.grow(fits);
				}
				spot.store().container().setChanged();
			}
			return stack.copyWithCount(stack.getCount() - fits);
		}

		@Override
		public ItemStack extractItem(int slot, int amount, boolean simulate) {
			Spot spot = this.spot(slot);
			if (spot == null) {
				return ItemStack.EMPTY;
			}
			ItemStack there = spot.stack();
			// A furnace only gives up what a hopper underneath it would get.
			if (amount <= 0 || !TinyItem.isTiny(there) || !LittleMachines.canTake(spot.store(), spot.slot(), there)) {
				return ItemStack.EMPTY;
			}
			if (simulate) {
				return there.copyWithCount(Math.min(amount, there.getCount()));
			}
			ItemStack taken = spot.store().container().removeItem(spot.slot(), amount);
			spot.store().container().setChanged();
			return taken;
		}

		@Override
		public int getSlotLimit(int slot) {
			Spot spot = this.spot(slot);
			return spot == null ? 0 : spot.store().container().getMaxStackSize();
		}

		@Override
		public boolean isItemValid(int slot, ItemStack stack) {
			Spot spot = this.spot(slot);
			if (spot == null || !TinyItem.isTiny(stack) || !spot.store().container().canPlaceItem(spot.slot(), stack)) {
				return false;
			}
			if (spot.store().container() instanceof WorldlyContainer sided) {
				Direction face = this.movement.getOpposite();
				return LittleMachines.reaches(sided, spot.slot(), face) && sided.canPlaceItemThroughFace(spot.slot(), stack, face);
			}
			return spot.store().kind() != LittleMachines.Kind.FURNACE || spot.slot() == LittleMachines.furnaceSlot(spot.store().container(), stack, this.movement);
		}
	}

	// Comparators

	/** What a comparator reads, given what it made of the blocks and wires in front of it by itself. */
	public static int compared(Level level, BlockPos pos, BlockState comparator, int signal) {
		Direction way = comparator.getValue(ComparatorBlock.FACING);
		BlockPos front = pos.relative(way);
		boolean little = Circuits.isHidden(level);
		Integer read = little ? little(front, way) : big(level, front, way);
		// Nor does it look past something that says how full it is, such as a barrel.
		BlockState ahead = level.getBlockState(front);
		if (read == null && signal < 15 && ahead.isRedstoneConductor(level, front) && !ahead.hasAnalogOutputSignal()) {
			BlockPos behind = front.relative(way);
			read = little ? little(behind, way) : big(level, behind, way);
		}
		if (read == null) {
			return signal;
		}
		// A little comparator reads one thing, like a big one. A big one may find little redstone next to the container.
		return little ? read : Math.max(signal, read);
	}

	/** How full the little things against the side of a block of pixels are, for a big comparator. Null when none. */
	@Nullable
	private static Integer big(Level level, BlockPos pos, Direction way) {
		if (!(level.getBlockEntity(pos) instanceof PixelBlockEntity pixels) || level.isClientSide()) {
			return null;
		}
		Integer most = null;
		// Not carts: a comparator only ever hears of those through a detector rail.
		for (LittleMachines.Store store : stores(pixels, way.getOpposite(), false)) {
			if (store.container() instanceof LittleContainer shelf && shelf.block() instanceof ShelfBlock) {
				// It matters which side of it this is, see below.
				continue;
			}
			int full = store.container() instanceof LittleComposter.Opening composter ? composter.fullness()
				// A jukebox and a crafter say something else than how full they are.
				: store.kind() == LittleMachines.Kind.LITTLE ? LittleDecor.signal(level, store.container())
				: AbstractContainerMenu.getRedstoneSignalFromContainer(store.container());
			most = most == null ? full : Math.max(most, full);
		}
		// Little lecterns, hives and statues hold nothing a hopper could reach, but a comparator reads them.
		for (int a = 0; a < PixelGrid.SIZE; a++) {
			for (int b = 0; b < PixelGrid.SIZE; b++) {
				Integer read = LittleKeepsakes.signal(pixels, onSide(way.getOpposite(), 0, a, b), way);
				if (read != null) {
					most = most == null ? read : Math.max(most, read);
				}
			}
		}
		return most;
	}

	/** What is at a spot of the hidden world out in the real one, for a little comparator. Null when it cannot say. */
	@Nullable
	private static Integer little(BlockPos hidden, Direction way) {
		Hidden.Owner owner = Hidden.owner(hidden);
		ServerLevel level = owner == null ? null : ServerLifecycleHooks.getCurrentServer().getLevel(owner.world());
		if (level == null || !level.isLoaded(owner.block())) {
			return null;
		}
		if (level.getBlockEntity(owner.block()) instanceof PixelBlockEntity pixels) {
			// The hidden world only has something in the way where these are, or for a lectern an empty one.
			Integer read = LittleKeepsakes.signal(pixels, Hidden.index(hidden), way);
			if (read != null) {
				return read;
			}
			LittleMachines.Store store = LittleMachines.built(pixels, Hidden.index(hidden));
			// Little chests, hoppers, composters and the like are read in the hidden world already, see CircuitFillMixin.
			if (store == null || store.kind() == LittleMachines.Kind.LITTLE || store.container() instanceof LittleComposter.Opening) {
				return null;
			}
			return AbstractContainerMenu.getRedstoneSignalFromContainer(store.container());
		}
		// Any part of a big chest, composter or cake is that thing.
		BlockState state = level.getBlockState(owner.block());
		return state.hasAnalogOutputSignal() ? state.getAnalogOutputSignal(level, owner.block(), way.getOpposite()) : null;
	}

	/** A big block next to these pixels got fuller or emptier, which little comparators against it want to know. */
	public static void reread(ServerLevel level, BlockPos pos, BlockPos from) {
		Direction side = Direction.getNearest(from.getX() - pos.getX(), from.getY() - pos.getY(), from.getZ() - pos.getZ(), null);
		if (side == null || !pos.relative(side).equals(from) || !Circuits.runs(level, pos) || !(level.getBlockEntity(pos) instanceof PixelBlockEntity pixels) || !pixels.grid().isWired()) {
			return;
		}
		// Right against it, or with one little block in between.
		for (int depth = 0; depth < 2; depth++) {
			for (int a = 0; a < PixelGrid.SIZE; a++) {
				for (int b = 0; b < PixelGrid.SIZE; b++) {
					int index = onSide(side, depth, a, b);
					BlockState state = pixels.grid().get(index);
					if (state.getBlock() instanceof ComparatorBlock && state.getValue(ComparatorBlock.FACING) == side) {
						Circuits.lookAgain(Hidden.of(level.dimension(), pos, index).relative(side, depth + 1));
					}
				}
			}
		}
	}

	// Observers

	/** A big block next to these pixels changed. In the hidden world it may look the same, so observers are told. */
	public static void watch(ServerLevel level, BlockPos pos, Direction side, BlockState neighbour) {
		if (neighbour.getBlock() instanceof PixelBlock || !Circuits.runs(level, pos)
			|| !(level.getBlockEntity(pos) instanceof PixelBlockEntity pixels) || !pixels.grid().isWired()) {
			return;
		}
		for (int a = 0; a < PixelGrid.SIZE; a++) {
			for (int b = 0; b < PixelGrid.SIZE; b++) {
				int index = onSide(side, 0, a, b);
				BlockState state = pixels.grid().get(index);
				if (state.getBlock() instanceof ObserverBlock && state.getValue(ObserverBlock.FACING) == side) {
					Circuits.glimpse(Hidden.of(level.dimension(), pos, index));
				}
			}
		}
	}

	/**
	 * A little furnace that goes out, a jukebox that gets a record and the like are only a block of obsidian in the hidden
	 * world, before as after, so the little observers that look at one are told.
	 */
	public static void watchLittle(ServerLevel level, BlockPos pos, PixelGrid before, PixelGrid after) {
		if (!before.hasBuildings() || !after.hasBuildings()) {
			return;
		}
		PixelLevel pixels = null;
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			Pixel old = before.pixel(i);
			Pixel now = after.pixel(i);
			if (old == now || !old.isBuilt() || !now.isBuilt() || old.state().getBlock() != now.state().getBlock() || !Circuits.looksTheSame(old.state(), now.state())) {
				continue;
			}
			pixels = pixels == null ? new PixelLevel(level) : pixels;
			BlockPos at = new PixelRegion(pos, i, 1).first();
			for (Direction side : Direction.values()) {
				BlockPos beside = at.relative(side);
				BlockState state = pixels.pixel(beside).state();
				// It may well be in the block next to this one, where nothing in here is part of a machine.
				if (state.getBlock() instanceof ObserverBlock && state.getValue(ObserverBlock.FACING) == side.getOpposite()
					&& Circuits.runs(level, PixelLevel.blockOf(beside))) {
					Circuits.glimpse(Hidden.of(level.dimension(), PixelLevel.blockOf(beside), PixelGrid.index(beside.getX() & 15, beside.getY() & 15, beside.getZ() & 15)));
				}
			}
		}
	}
}
