package shrinkbeyond.play;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.ItemTags;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.CopperChestBlock;
import net.minecraft.world.level.block.DecoratedPotBlock;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.ShelfBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.Saving;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelRegion;

/**
 * What is in a dispenser, hopper, crafter, chest, barrel, shulker box, decorated pot or chiseled bookshelf made of a
 * single pixel, or in a little minecart. Only tiny things can be put in.
 */
public final class LittleContainer extends SimpleContainer {
	private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, ShrinkBeyond.ID);
	public static final RegistryObject<MenuType<DispenserMenu>> DISPENSER_MENU = MENUS.register(
		"tiny_dispenser", () -> IForgeMenuType.create((id, inventory, data) -> new Dispensing(id, inventory, new SimpleContainer(9), player -> true))
	);
	public static final RegistryObject<MenuType<HopperMenu>> HOPPER_MENU = MENUS.register(
		"tiny_hopper", () -> IForgeMenuType.create((id, inventory, data) -> new Hopping(id, inventory, new SimpleContainer(5), player -> true))
	);
	public static final RegistryObject<MenuType<ChestMenu>> CHEST_MENU = MENUS.register(
		"tiny_chest", () -> IForgeMenuType.create((id, inventory, data) -> new Storing(id, inventory, new SimpleContainer(27), player -> true))
	);
	public static final RegistryObject<MenuType<ChestMenu>> DOUBLE_CHEST_MENU = MENUS.register(
		"tiny_double_chest", () -> IForgeMenuType.create((id, inventory, data) -> new Storing(id, inventory, new SimpleContainer(54), player -> true))
	);

	/** The block this is the inside of. */
	private Block block;
	@Nullable
	private final Runnable changed;
	/** How long a hopper waits before it moves the next thing. */
	int cooldown;
	/** When a hopper last had its turn. */
	long tickedAt;
	/** The slots of a crafter that were shut, a bit for each. */
	int disabled;
	/** The slot of a chiseled bookshelf that something was last put into or taken out of, or -1. */
	int lastSlot = -1;
	/** What an anvil named it. */
	@Nullable
	private Component name;

	public LittleContainer(Block block, @Nullable Runnable changed) {
		super(block instanceof HopperBlock ? 5 : isStorage(block) ? 27
			: block instanceof JukeboxBlock || block instanceof DecoratedPotBlock ? 1 : block instanceof ChiseledBookShelfBlock ? 6
			: block instanceof ShelfBlock ? LittleShelves.SLOTS : 9);
		this.block = block;
		this.changed = changed;
	}

	public static void register(BusGroup group) {
		MENUS.register(group);
	}

	public static boolean isOne(BlockState state) {
		return state.getBlock() instanceof DispenserBlock || state.getBlock() instanceof HopperBlock || isStorage(state.getBlock())
			|| state.getBlock() instanceof JukeboxBlock || state.getBlock() instanceof CrafterBlock
			|| LittleKeepsakes.hasNoScreen(state);
	}

	/** What a comparator reads from a crafter: how many slots are filled or shut. */
	int taken() {
		int taken = 0;
		for (int slot = 0; slot < this.getContainerSize(); slot++) {
			taken += !this.getItem(slot).isEmpty() || (this.disabled >> slot & 1) != 0 ? 1 : 0;
		}
		return taken;
	}

	private static boolean isStorage(Block block) {
		return block instanceof ChestBlock || block instanceof BarrelBlock || block instanceof ShulkerBoxBlock;
	}

	@Nullable
	public Component name() {
		return this.name;
	}

	/** Takes over the name, and what was already in it, from the item this was placed with. */
	public void fillFrom(ItemStack placed) {
		this.name = placed.get(DataComponents.CUSTOM_NAME);
		placed.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(this.getItems());
		this.setChanged();
	}

	/** What belongs to it apart from what is in it, or null when there is nothing special about it. */
	@Nullable
	public LittleDetails details() {
		return this.name == null && this.disabled == 0 ? null : new LittleDetails(this.block, null, this.name, this.disabled);
	}

	void take(LittleDetails details) {
		this.name = details.name();
		this.disabled = details.disabled();
		this.setChanged();
	}

	public Block block() {
		return this.block;
	}

	/** Whether this is still the inside of what is there. A copper chest that weathers, or is scraped or waxed, stays the same chest. */
	public boolean stays(BlockState state) {
		if (isSame(this.block, state.getBlock())) {
			this.block = state.getBlock();
			return true;
		}
		return false;
	}

	static boolean isSame(Block one, Block other) {
		return one == other || one instanceof CopperChestBlock && other instanceof CopperChestBlock;
	}

	@Override
	public void setChanged() {
		super.setChanged();
		if (this.changed != null) {
			this.changed.run();
		}
	}

	/** Something put into a shut slot of a crafter opens it. */
	@Override
	public void setItem(int slot, ItemStack stack) {
		this.disabled &= ~(1 << slot);
		this.lastSlot = slot;
		super.setItem(slot, stack);
	}

	@Override
	public ItemStack removeItem(int slot, int amount) {
		this.lastSlot = this.getItem(slot).isEmpty() ? this.lastSlot : slot;
		return super.removeItem(slot, amount);
	}

	/** A chiseled bookshelf has room for one book in each slot. */
	@Override
	public int getMaxStackSize() {
		return this.block instanceof ChiseledBookShelfBlock ? 1 : super.getMaxStackSize();
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		// A crafter is filled evenly, and not where a slot is shut.
		if (this.block instanceof CrafterBlock) {
			return TinyItem.isTiny(stack) && this.isNextToFill(slot);
		}
		// A bookshelf takes books, one to a slot.
		if (this.block instanceof ChiseledBookShelfBlock) {
			return TinyItem.isTiny(stack) && TinyItem.grow(stack).is(ItemTags.BOOKSHELF_BOOKS) && this.getItem(slot).isEmpty();
		}
		// A jukebox takes one disc.
		if (this.block instanceof JukeboxBlock) {
			return TinyItem.isTiny(stack) && stack.has(DataComponents.JUKEBOX_PLAYABLE) && this.getItem(slot).isEmpty();
		}
		// No box goes into a box.
		return TinyItem.isTiny(stack) && (!(this.block instanceof ShulkerBoxBlock) || TinyItem.fitsInItems(stack));
	}

	/** The rule of the big crafter: no later slot is empty or holds fewer of the same. */
	private boolean isNextToFill(int slot) {
		ItemStack there = this.getItem(slot);
		if ((this.disabled >> slot & 1) != 0 || there.getCount() >= there.getMaxStackSize()) {
			return false;
		}
		for (int later = slot + 1; !there.isEmpty() && later < this.getContainerSize(); later++) {
			ItemStack other = this.getItem(later);
			if ((this.disabled >> later & 1) == 0
				&& (other.isEmpty() || other.getCount() < there.getCount() && ItemStack.isSameItemSameComponents(other, there))) {
				return false;
			}
		}
		return true;
	}

	/** How many of a stack that arrives at once belong in this slot: a crafter spreads them over the ones that take them. */
	int share(int slot, ItemStack stack) {
		if (!(this.block instanceof CrafterBlock)) {
			return stack.getCount();
		}
		int open = 0;
		for (int later = slot; later < this.getContainerSize(); later++) {
			ItemStack there = this.getItem(later);
			if ((this.disabled >> later & 1) == 0 && (there.isEmpty() || ItemStack.isSameItemSameComponents(there, stack))) {
				open++;
			}
		}
		return Mth.positiveCeilDiv(stack.getCount(), Math.max(1, open));
	}

	public CompoundTag save(HolderGetter.Provider registries) {
		CompoundTag tag = Saving.items(registries, this.getItems());
		tag.putString("block", BuiltInRegistries.BLOCK.getKey(this.block).toString());
		tag.putInt("cooldown", this.cooldown);
		tag.putInt("disabled", this.disabled);
		tag.putInt("last_slot", this.lastSlot);
		if (this.name != null) {
			Saving.text(registries, tag, "name", this.name);
		}
		return tag;
	}

	public static Block blockIn(CompoundTag tag) {
		return BuiltInRegistries.BLOCK.getValue(Identifier.parse(tag.getStringOr("block", "")));
	}

	public void load(CompoundTag tag, HolderGetter.Provider registries) {
		Saving.items(registries, tag, this.getItems());
		this.cooldown = tag.getIntOr("cooldown", 0);
		// After the items, which would open their slots again.
		this.disabled = tag.getIntOr("disabled", 0);
		this.lastSlot = tag.contains("last_slot") ? tag.getIntOr("last_slot", 0) : -1;
		this.name = Saving.text(registries, tag, "name");
	}

	/**
	 * Everything in it falls to the floor, when the block is gone. A shulker box falls as one thing with all of it still
	 * inside, which is the only way to get one back, so that it is never there twice.
	 */
	public void spill(Level level, PixelRegion pixel) {
		if (this.block instanceof ShulkerBoxBlock) {
			ItemStack box = new ItemStack(this.block);
			box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(this.getItems()));
			if (this.name != null) {
				box.set(DataComponents.CUSTOM_NAME, this.name);
			}
			this.clearContent();
			TinyDrops.scatter(level, pixel, List.of(TinyItem.shrink(box)));
			return;
		}
		if (this.block instanceof JukeboxBlock && !this.isEmpty()) {
			LittleDecor.stopMusic(level, pixel);
		}
		List<ItemStack> inside = this.removeAllItems().stream().filter(stack -> !stack.isEmpty()).toList();
		TinyDrops.scatter(level, pixel, inside);
	}

	public void open(Player player, PixelRegion pixel) {
		if (this.block instanceof CrafterBlock) {
			LittleCrafter.open(player, this, pixel);
			return;
		}
		this.open(player, this.name != null ? this.name : this.block.getName(), opener -> this.isStillAt(opener, pixel));
	}

	/** Shows what is in it, for as long as it can still be used. */
	public void open(Player player, Component title, Predicate<Player> still) {
		if (this.getContainerSize() == 27) {
			openStorage(player, this, title, still);
			return;
		}
		player.openMenu(new SimpleMenuProvider(
			(id, inventory, opener) -> this.getContainerSize() == 5 ? new Hopping(id, inventory, this, still) : new Dispensing(id, inventory, this, still),
			title
		));
	}

	/** The chest screen, for three or six rows of anything that holds tiny things. */
	static void openStorage(Player player, Container container, Component title, Predicate<Player> still) {
		player.openMenu(new SimpleMenuProvider((id, inventory, opener) -> new Storing(id, inventory, container, still), title));
	}

	/** Puts a slot that only takes tiny things where each of the container's slots is. */
	private static void onlyTiny(AbstractContainerMenu menu, Container container) {
		for (int i = 0; i < container.getContainerSize(); i++) {
			Slot old = menu.slots.get(i);
			Slot slot = new Slot(container, i, old.x, old.y, old.getSection()) {
				@Override
				public boolean mayPlace(ItemStack stack) {
					return TinyItem.isTiny(stack) && container.canPlaceItem(this.getContainerSlot(), stack);
				}
			};
			slot.index = old.index;
			menu.slots.set(i, slot);
		}
	}

	boolean isStillAt(Player player, PixelRegion pixel) {
		return this.isIn(player.level(), pixel) && PixelActions.canReach(player, pixel);
	}

	/** Not when it was broken and another one like it stands there now, as what is put in here would be lost. */
	boolean isIn(Level level, PixelRegion pixel) {
		return level.getBlockEntity(pixel.pos()) instanceof PixelBlockEntity pixels && pixels.container(pixel.corner()) == this;
	}

	/** The normal dispenser screen, also for droppers. */
	private static final class Dispensing extends DispenserMenu {
		private final Predicate<Player> still;

		private Dispensing(int id, Inventory inventory, Container container, Predicate<Player> still) {
			super(id, inventory, container);
			this.still = still;
			onlyTiny(this, container);
		}

		@Override
		public MenuType<?> getType() {
			return DISPENSER_MENU.get();
		}

		@Override
		public boolean stillValid(Player player) {
			return this.still.test(player);
		}
	}

	private static final class Hopping extends HopperMenu {
		private final Predicate<Player> still;

		private Hopping(int id, Inventory inventory, Container container, Predicate<Player> still) {
			super(id, inventory, container);
			this.still = still;
			onlyTiny(this, container);
		}

		@Override
		public MenuType<?> getType() {
			return HOPPER_MENU.get();
		}

		@Override
		public boolean stillValid(Player player) {
			return this.still.test(player);
		}
	}

	/** The normal chest screen, for little chests and the like, and the chest on a little minecart. */
	private static final class Storing extends ChestMenu {
		private final Predicate<Player> still;

		private Storing(int id, Inventory inventory, Container container, Predicate<Player> still) {
			super(container.getContainerSize() > 27 ? DOUBLE_CHEST_MENU.get() : CHEST_MENU.get(), id, inventory, container, container.getContainerSize() / 9);
			this.still = still;
			onlyTiny(this, container);
		}

		@Override
		public boolean stillValid(Player player) {
			return this.still.test(player);
		}

		/** The game adds to a pile that is there without asking the slot, which an ender chest may hold normal ones in. */
		@Override
		public ItemStack quickMoveStack(Player player, int index) {
			boolean putting = index >= this.getRowCount() * 9;
			return putting && !TinyItem.isTiny(this.slots.get(index).getItem()) ? ItemStack.EMPTY : super.quickMoveStack(player, index);
		}
	}
}
