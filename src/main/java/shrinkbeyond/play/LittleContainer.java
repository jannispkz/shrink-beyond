package shrinkbeyond.play;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;

/** What is in a dispenser, dropper or hopper made of a single pixel, or in a little minecart. It only holds tiny things. */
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

	/** The block this is the inside of. */
	private final Block block;
	@Nullable
	private final Runnable changed;
	/** How long a hopper waits before it moves the next thing. */
	int cooldown;

	public LittleContainer(Block block, @Nullable Runnable changed) {
		super(block instanceof HopperBlock ? 5 : block instanceof ChestBlock ? 27 : 9);
		this.block = block;
		this.changed = changed;
	}

	public static void register(IEventBus bus) {
		MENUS.register(bus);
	}

	public static boolean isOne(BlockState state) {
		return state.getBlock() instanceof DispenserBlock || state.getBlock() instanceof HopperBlock;
	}

	public Block block() {
		return this.block;
	}

	@Override
	public void setChanged() {
		super.setChanged();
		if (this.changed != null) {
			this.changed.run();
		}
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		return TinyItem.isTiny(stack);
	}

	public CompoundTag save(HolderLookup.Provider registries) {
		CompoundTag tag = ContainerHelper.saveAllItems(new CompoundTag(), this.getItems(), registries);
		tag.putString("block", BuiltInRegistries.BLOCK.getKey(this.block).toString());
		tag.putInt("cooldown", this.cooldown);
		return tag;
	}

	public static Block blockIn(CompoundTag tag) {
		return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(tag.getString("block")));
	}

	public void load(CompoundTag tag, HolderLookup.Provider registries) {
		ContainerHelper.loadAllItems(tag, this.getItems(), registries);
		this.cooldown = tag.getInt("cooldown");
	}

	/** Everything in it falls to the floor, when the block is gone. */
	public void spill(Level level, PixelRegion pixel) {
		List<ItemStack> inside = this.removeAllItems().stream().filter(stack -> !stack.isEmpty()).toList();
		TinyDrops.scatter(level, pixel, inside);
	}

	public void open(Player player, PixelRegion pixel) {
		this.open(player, this.block.getName(), opener -> isStillThere(opener, this.block, pixel));
	}

	/** Shows what is in it, for as long as it can still be used. */
	public void open(Player player, Component title, Predicate<Player> still) {
		player.openMenu(new SimpleMenuProvider(
			(id, inventory, opener) -> switch (this.getContainerSize()) {
				case 5 -> new Hopping(id, inventory, this, still);
				case 27 -> new Storing(id, inventory, this, still);
				default -> new Dispensing(id, inventory, this, still);
			},
			title
		));
	}

	/** Puts a slot that only takes tiny things where each of the container's slots is. */
	private static void onlyTiny(AbstractContainerMenu menu, Container container) {
		for (int i = 0; i < container.getContainerSize(); i++) {
			Slot old = menu.slots.get(i);
			Slot slot = new Slot(container, i, old.x, old.y) {
				@Override
				public boolean mayPlace(ItemStack stack) {
					return TinyItem.isTiny(stack);
				}
			};
			slot.index = old.index;
			menu.slots.set(i, slot);
		}
	}

	private static boolean isStillThere(Player player, Block block, PixelRegion pixel) {
		PixelGrid grid = Pixels.read(player.level(), pixel.pos());
		return grid != null && grid.get(pixel.corner()).is(block) && PixelActions.canReach(player, pixel);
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

	/** The normal chest screen, for the chest on a little minecart. */
	private static final class Storing extends ChestMenu {
		private final Predicate<Player> still;

		private Storing(int id, Inventory inventory, Container container, Predicate<Player> still) {
			super(CHEST_MENU.get(), id, inventory, container, 3);
			this.still = still;
			onlyTiny(this, container);
		}

		@Override
		public boolean stillValid(Player player) {
			return this.still.test(player);
		}
	}
}
