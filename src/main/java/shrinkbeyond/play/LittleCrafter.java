package shrinkbeyond.play;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CrafterMenu;
import net.minecraft.world.inventory.CrafterSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;

/**
 * The grid of a crafter made of a single pixel, as the game wants to see one. What is in it stays in its little
 * container. Recipes get to see normal things, and what comes of them is tiny.
 */
public final class LittleCrafter implements CraftingContainer {
	private final LittleContainer inside;

	private LittleCrafter(LittleContainer inside) {
		this.inside = inside;
	}

	/** The normal crafter screen. */
	static void open(Player player, LittleContainer inside, PixelRegion region) {
		LittleCrafter grid = new LittleCrafter(inside);
		player.openMenu(new SimpleMenuProvider((id, inventory, opener) -> new Menu(id, inventory, grid, region), inside.block().getName()));
	}

	/** Shuts or opens an empty slot, from a click in the screen. */
	public void setSlotState(int slot, boolean open) {
		if (slot >= 0 && slot < this.inside.getContainerSize() && this.inside.getItem(slot).isEmpty()) {
			this.inside.disabled = open ? this.inside.disabled & ~(1 << slot) : this.inside.disabled | 1 << slot;
			this.inside.setChanged();
		}
	}

	/** Redstone set off a little crafter. The one in the hidden world, which redstone sees, lights up for it. */
	public static void craft(ServerLevel level, PixelRegion region, BlockState state, LittleContainer inside, ServerLevel hidden, BlockPos there) {
		LittleCrafter grid = new LittleCrafter(inside);
		CraftingInput input = grid.asCraftInput();
		Optional<RecipeHolder<CraftingRecipe>> recipe = CrafterBlock.getPotentialResults(level, input);
		ItemStack made = recipe.map(found -> found.value().assemble(input, level.registryAccess())).orElse(ItemStack.EMPTY);
		if (made.isEmpty()) {
			LittleMachines.sound(level, region, SoundEvents.CRAFTER_FAIL);
			return;
		}
		if (hidden.getBlockEntity(there) instanceof CrafterBlockEntity lit) {
			lit.setCraftingTicksRemaining(6);
			hidden.setBlock(there, hidden.getBlockState(there).setValue(CrafterBlock.CRAFTING, true), 2);
		}
		made.onCraftedBySystem(level);
		List<ItemStack> out = new ArrayList<>();
		out.add(made);
		// Empty buckets and the like come out too.
		recipe.get().value().getRemainingItems(input).stream().filter(left -> !left.isEmpty()).forEach(out::add);
		inside.getItems().stream().filter(stack -> !stack.isEmpty()).forEach(stack -> stack.shrink(1));
		inside.setChanged();
		for (ItemStack stack : out) {
			LittleMachines.send(level, region, state.getValue(BlockStateProperties.ORIENTATION).front(), TinyItem.shrink(stack));
		}
		LittleMachines.sound(level, region, SoundEvents.CRAFTER_CRAFT);
	}

	@Override
	public CraftingInput asCraftInput() {
		return TinyCrafting.grow(CraftingContainer.super.asCraftInput());
	}

	@Override
	public int getWidth() {
		return 3;
	}

	@Override
	public int getHeight() {
		return 3;
	}

	@Override
	public List<ItemStack> getItems() {
		NonNullList<ItemStack> items = this.inside.getItems();
		return List.copyOf(items);
	}

	@Override
	public void fillStackedContents(StackedContents contents) {
		this.getItems().forEach(stack -> contents.accountSimpleStack(TinyItem.grow(stack)));
	}

	@Override
	public int getContainerSize() {
		return this.inside.getContainerSize();
	}

	@Override
	public boolean isEmpty() {
		return this.inside.isEmpty();
	}

	@Override
	public ItemStack getItem(int slot) {
		return this.inside.getItem(slot);
	}

	@Override
	public ItemStack removeItem(int slot, int count) {
		return this.inside.removeItem(slot, count);
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		return this.inside.removeItemNoUpdate(slot);
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		this.inside.setItem(slot, stack);
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		return this.inside.canPlaceItem(slot, stack);
	}

	@Override
	public void setChanged() {
		this.inside.setChanged();
	}

	@Override
	public boolean stillValid(Player player) {
		return true;
	}

	@Override
	public void clearContent() {
		this.inside.clearContent();
	}

	private static final class Menu extends CrafterMenu {
		private final PixelRegion region;

		private Menu(int id, Inventory inventory, LittleCrafter grid, PixelRegion region) {
			super(id, inventory, grid, data(inventory.player, grid.inside, region));
			this.region = region;
			for (int i = 0; i < grid.getContainerSize(); i++) {
				Slot old = this.slots.get(i);
				Slot slot = new CrafterSlot(grid, i, old.x, old.y, this) {
					@Override
					public boolean mayPlace(ItemStack stack) {
						return TinyItem.isTiny(stack) && super.mayPlace(stack);
					}
				};
				slot.index = old.index;
				this.slots.set(i, slot);
			}
		}

		/** Which slots are shut, and whether it has power. */
		private static ContainerData data(Player player, LittleContainer inside, PixelRegion region) {
			return new ContainerData() {
				@Override
				public int get(int index) {
					if (index < 9) {
						return inside.disabled >> index & 1;
					}
					PixelGrid grid = Pixels.read(player.level(), region.pos());
					BlockState state = grid == null ? null : grid.get(region.corner());
					return state != null && state.hasProperty(BlockStateProperties.TRIGGERED) && state.getValue(BlockStateProperties.TRIGGERED) ? 1 : 0;
				}

				@Override
				public void set(int index, int value) {
				}

				@Override
				public int getCount() {
					return 10;
				}
			};
		}

		/** What the game shows as the result is the normal thing, so that is made small. */
		@Override
		public void slotChanged(AbstractContainerMenu menu, int slot, ItemStack stack) {
			super.slotChanged(menu, slot, stack);
			Slot result = this.slots.get(this.slots.size() - 1);
			if (!result.getItem().isEmpty()) {
				result.set(TinyItem.shrink(result.getItem()));
			}
		}

		@Override
		public boolean stillValid(Player player) {
			PixelGrid grid = Pixels.read(player.level(), this.region.pos());
			return grid != null && grid.get(this.region.corner()).getBlock() instanceof CrafterBlock && PixelActions.canReach(player, this.region);
		}
	}
}
