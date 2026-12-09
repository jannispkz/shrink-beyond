package shrinkbeyond.play;

import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;

/**
 * What is in a furnace made of a single pixel. It smelts and burns tiny things, as fast as a normal furnace does
 * normal ones.
 */
public final class TinyFurnace extends SimpleContainer {
	private static final int INPUT = 0;
	private static final int FUEL = 1;
	private static final int OUTPUT = 2;
	private static final int COOKING_TICKS = 200;

	private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, ShrinkBeyond.ID);
	public static final RegistryObject<MenuType<FurnaceMenu>> MENU = MENUS.register(
		"tiny_furnace", () -> IForgeMenuType.create((id, inventory, data) -> new Menu(id, inventory))
	);

	private final Runnable changed;
	private int litTime;
	private int litDuration;
	private int progress;
	private int cookingTime = COOKING_TICKS;

	/** What the screen shows, in the order the furnace screen expects. */
	private final ContainerData data = new ContainerData() {
		@Override
		public int get(int index) {
			return switch (index) {
				case 0 -> TinyFurnace.this.litTime;
				case 1 -> TinyFurnace.this.litDuration;
				case 2 -> TinyFurnace.this.progress;
				default -> TinyFurnace.this.cookingTime;
			};
		}

		@Override
		public void set(int index, int value) {
		}

		@Override
		public int getCount() {
			return 4;
		}
	};

	public TinyFurnace(Runnable changed) {
		super(3);
		this.changed = changed;
	}

	public static void register(IEventBus bus) {
		MENUS.register(bus);
	}

	public boolean isLit() {
		return this.litTime > 0;
	}

	@Override
	public void setChanged() {
		super.setChanged();
		// Not there yet while the container itself is being made.
		if (this.changed != null) {
			this.changed.run();
		}
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		if (slot == INPUT && !ItemStack.isSameItemSameComponents(this.getItem(slot), stack)) {
			this.progress = 0;
		}
		super.setItem(slot, stack);
	}

	/** One tick of burning and smelting. */
	public void tick(ServerLevel level) {
		boolean wasLit = this.isLit();
		int before = this.progress;
		if (wasLit) {
			this.litTime--;
		}

		ItemStack input = this.getItem(INPUT);
		ItemStack result = ItemStack.EMPTY;
		if (TinyItem.isTiny(input)) {
			SingleRecipeInput normal = new SingleRecipeInput(TinyItem.grow(input));
			var recipe = level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, normal, level).orElse(null);
			if (recipe != null) {
				this.cookingTime = recipe.value().getCookingTime();
				result = TinyItem.shrink(recipe.value().assemble(normal, level.registryAccess()));
			}
		}
		boolean canSmelt = !result.isEmpty() && this.hasRoomFor(result);

		ItemStack fuel = this.getItem(FUEL);
		if (!this.isLit() && canSmelt && TinyItem.isTiny(fuel)) {
			this.litTime = ForgeHooks.getBurnTime(TinyItem.grow(fuel), RecipeType.SMELTING);
			this.litDuration = this.litTime;
			if (this.isLit()) {
				ItemStack rest = TinyItem.shrink(TinyItem.grow(fuel).getCraftingRemainingItem());
				fuel.shrink(1);
				if (fuel.isEmpty()) {
					this.setItem(FUEL, rest);
				}
			}
		}

		if (this.isLit() && canSmelt) {
			if (++this.progress >= this.cookingTime) {
				this.progress = 0;
				ItemStack output = this.getItem(OUTPUT);
				if (output.isEmpty()) {
					this.setItem(OUTPUT, result);
				} else {
					output.grow(result.getCount());
				}
				input.shrink(1);
			}
		} else {
			this.progress = canSmelt ? Math.max(0, this.progress - 2) : 0;
		}
		if (wasLit || this.isLit() || before != this.progress) {
			this.setChanged();
		}
	}

	private boolean hasRoomFor(ItemStack result) {
		ItemStack output = this.getItem(OUTPUT);
		return output.isEmpty()
			|| ItemStack.isSameItemSameComponents(output, result) && output.getCount() + result.getCount() <= output.getMaxStackSize();
	}

	public CompoundTag save(HolderLookup.Provider registries) {
		CompoundTag tag = ContainerHelper.saveAllItems(new CompoundTag(), this.getItems(), registries);
		tag.putInt("lit", this.litTime);
		tag.putInt("lit_for", this.litDuration);
		tag.putInt("progress", this.progress);
		return tag;
	}

	public void load(CompoundTag tag, HolderLookup.Provider registries) {
		ContainerHelper.loadAllItems(tag, this.getItems(), registries);
		this.litTime = tag.getInt("lit");
		this.litDuration = tag.getInt("lit_for");
		this.progress = tag.getInt("progress");
	}

	/** Everything in it falls to the floor, when the furnace is gone. */
	public void spill(Level level, PixelRegion pixel) {
		List<ItemStack> inside = this.removeAllItems().stream().filter(stack -> !stack.isEmpty()).toList();
		TinyDrops.scatter(level, pixel, inside);
	}

	public void open(Player player, PixelRegion pixel) {
		player.openMenu(new SimpleMenuProvider(
			(id, inventory, opener) -> new Menu(id, inventory, this, pixel), Component.translatable("container.furnace")
		));
	}

	/** The normal furnace screen, but it takes tiny things. */
	public static final class Menu extends FurnaceMenu {
		@Nullable
		private final PixelRegion pixel;

		private Menu(int id, Inventory inventory) {
			super(id, inventory);
			this.pixel = null;
		}

		private Menu(int id, Inventory inventory, TinyFurnace furnace, PixelRegion pixel) {
			super(id, inventory, furnace, furnace.data);
			this.pixel = pixel;
		}

		@Override
		public MenuType<?> getType() {
			return MENU.get();
		}

		@Override
		protected boolean canSmelt(ItemStack stack) {
			return TinyItem.isTiny(stack) && super.canSmelt(TinyItem.grow(stack));
		}

		@Override
		protected boolean isFuel(ItemStack stack) {
			return TinyItem.isTiny(stack) && super.isFuel(TinyItem.grow(stack));
		}

		@Override
		public boolean recipeMatches(RecipeHolder<AbstractCookingRecipe> recipe) {
			return recipe.value().matches(new SingleRecipeInput(TinyItem.grow(this.getSlot(INPUT).getItem())), this.level);
		}

		@Override
		public boolean stillValid(Player player) {
			if (this.pixel == null) {
				return true;
			}
			PixelGrid grid = Pixels.read(player.level(), this.pixel.pos());
			return grid != null && grid.get(this.pixel.corner()).is(Blocks.FURNACE) && PixelActions.canReach(player, this.pixel);
		}
	}
}
