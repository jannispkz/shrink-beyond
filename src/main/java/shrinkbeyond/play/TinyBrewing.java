package shrinkbeyond.play;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BrewingStandBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.size.TinyVoices;

/**
 * What is in a brewing stand made of a single pixel. It brews tiny potions from tiny things, the way a big one brews
 * big ones. Three bottles, then the ingredient, then the blaze powder it runs on.
 */
final class TinyBrewing extends SimpleContainer implements LittleStation, WorldlyContainer {
	private static final int BOTTLES = 3;
	private static final int INGREDIENT = 3;
	private static final int FUEL = 4;
	private static final int BREWING_TICKS = 400;
	private static final int BREWS_PER_POWDER = 20;
	private static final int[] FROM_ABOVE = {INGREDIENT};
	private static final int[] FROM_BELOW = {0, 1, 2, INGREDIENT};
	private static final int[] FROM_SIDES = {0, 1, 2, FUEL};

	private final Runnable changed;
	/** Known once it has ticked or been opened, for what hoppers ask about. */
	@Nullable
	private PotionBrewing recipes;
	private int brewTime;
	private int fuel;
	@Nullable
	private Item brewing;

	private final ContainerData data = new ContainerData() {
		@Override
		public int get(int index) {
			return index == 0 ? TinyBrewing.this.brewTime : TinyBrewing.this.fuel;
		}

		@Override
		public void set(int index, int value) {
		}

		@Override
		public int getCount() {
			return 2;
		}
	};

	TinyBrewing(Runnable changed) {
		super(5);
		this.changed = changed;
	}

	@Override
	public Block block() {
		return Blocks.BREWING_STAND;
	}

	@Override
	public void setChanged() {
		super.setChanged();
		if (this.changed != null) {
			this.changed.run();
		}
	}

	/** What goes in each slot, which is the same for the screen and for hoppers. */
	private static boolean fits(PotionBrewing recipes, int slot, ItemStack stack) {
		if (!TinyItem.isTiny(stack)) {
			return false;
		}
		ItemStack normal = TinyItem.grow(stack).copyWithCount(1);
		if (slot == FUEL) {
			return normal.is(Items.BLAZE_POWDER);
		}
		return slot == INGREDIENT ? recipes.isIngredient(normal) : recipes.isValidInput(normal);
	}

	/** The brew of the ingredient and this bottle, or empty when they do not mix. */
	private ItemStack brew(PotionBrewing recipes, ItemStack bottle) {
		ItemStack ingredient = this.getItem(INGREDIENT);
		if (!TinyItem.isTiny(ingredient) || bottle.isEmpty()) {
			return ItemStack.EMPTY;
		}
		return TinyItem.shrink(recipes.mix(TinyItem.grow(ingredient), TinyItem.grow(bottle)));
	}

	private boolean canBrew(PotionBrewing recipes) {
		for (int slot = 0; slot < BOTTLES; slot++) {
			if (!this.brew(recipes, this.getItem(slot)).isEmpty()) {
				return true;
			}
		}
		return false;
	}

	@Override
	public BlockState tick(ServerLevel level, PixelRegion pixel, BlockState state) {
		this.recipes = level.potionBrewing();
		ItemStack powder = this.getItem(FUEL);
		if (this.fuel <= 0 && fits(this.recipes, FUEL, powder)) {
			this.fuel = BREWS_PER_POWDER;
			powder.shrink(1);
			this.setChanged();
		}

		boolean canBrew = this.canBrew(this.recipes);
		ItemStack ingredient = this.getItem(INGREDIENT);
		if (this.brewTime > 0) {
			this.brewTime--;
			if (this.brewTime == 0 && canBrew) {
				this.finish(level, pixel);
			} else if (!canBrew || TinyItem.grow(ingredient).getItem() != this.brewing) {
				this.brewTime = 0;
			}
			this.setChanged();
		} else if (canBrew && this.fuel > 0) {
			this.fuel--;
			this.brewTime = BREWING_TICKS;
			this.brewing = TinyItem.grow(ingredient).getItem();
			this.setChanged();
		}

		BlockState shown = state;
		for (int slot = 0; slot < BOTTLES; slot++) {
			boolean there = !this.getItem(slot).isEmpty();
			if (shown.getValue(BrewingStandBlock.HAS_BOTTLE[slot]) != there) {
				shown = shown.setValue(BrewingStandBlock.HAS_BOTTLE[slot], there);
			}
		}
		return shown;
	}

	private void finish(ServerLevel level, PixelRegion pixel) {
		for (int slot = 0; slot < BOTTLES; slot++) {
			ItemStack brewed = this.brew(this.recipes, this.getItem(slot));
			if (!brewed.isEmpty()) {
				this.setItem(slot, brewed);
			}
		}
		ItemStack ingredient = this.getItem(INGREDIENT);
		// Dragon's breath leaves its bottle behind.
		ItemStack left = TinyItem.shrink(TinyItem.grow(ingredient).getCraftingRemainingItem());
		ingredient.shrink(1);
		if (ingredient.isEmpty()) {
			this.setItem(INGREDIENT, left);
		} else if (!left.isEmpty()) {
			TinyDrops.scatter(level, pixel, List.of(left));
		}
		Vec3 at = pixel.box().getCenter();
		TinyVoices.little(level, null, at, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 1.0F, 1.0F);
	}

	@Override
	public void spill(Level level, PixelRegion pixel) {
		TinyDrops.scatter(level, pixel, this.removeAllItems().stream().filter(stack -> !stack.isEmpty()).toList());
	}

	@Override
	public CompoundTag save(HolderLookup.Provider registries) {
		CompoundTag tag = ContainerHelper.saveAllItems(new CompoundTag(), this.getItems(), registries);
		tag.putInt("brewing", this.brewTime);
		tag.putInt("fuel", this.fuel);
		return tag;
	}

	@Override
	public void load(CompoundTag tag, HolderLookup.Provider registries) {
		ContainerHelper.loadAllItems(tag, this.getItems(), registries);
		this.brewTime = tag.getInt("brewing");
		this.fuel = tag.getInt("fuel");
		if (this.brewTime > 0) {
			this.brewing = TinyItem.grow(this.getItem(INGREDIENT)).getItem();
		}
	}

	@Override
	public int[] getSlotsForFace(Direction face) {
		if (face == Direction.UP) {
			return FROM_ABOVE;
		}
		return face == Direction.DOWN ? FROM_BELOW : FROM_SIDES;
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		return this.recipes != null && fits(this.recipes, slot, stack) && (slot >= BOTTLES || this.getItem(slot).isEmpty());
	}

	@Override
	public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction face) {
		return this.canPlaceItem(slot, stack);
	}

	@Override
	public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction face) {
		// Little hoppers ask about every slot, and may not take the fire out from under it.
		return slot == INGREDIENT ? TinyItem.grow(stack).is(Items.GLASS_BOTTLE) : slot != FUEL || face != Direction.DOWN;
	}

	void open(Player player, PixelRegion pixel) {
		this.recipes = player.level().potionBrewing();
		player.openMenu(new SimpleMenuProvider((id, inventory, opener) -> new Menu(id, inventory, this, this.data, pixel), Component.translatable("container.brewing")));
	}

	/** The normal brewing screen, but its slots take tiny things. */
	static final class Menu extends BrewingStandMenu {
		@Nullable
		private final PixelRegion pixel;
		private final Container inside;
		private final PotionBrewing recipes;

		Menu(int id, Inventory inventory) {
			this(id, inventory, new SimpleContainer(5), new SimpleContainerData(2), null);
		}

		private Menu(int id, Inventory inventory, Container inside, ContainerData data, @Nullable PixelRegion pixel) {
			super(id, inventory, inside, data);
			this.pixel = pixel;
			this.inside = inside;
			this.recipes = inventory.player.level().potionBrewing();
			for (int index = 0; index <= FUEL; index++) {
				Slot old = this.slots.get(index);
				Slot slot = new Slot(inside, index, old.x, old.y) {
					@Override
					public boolean mayPlace(ItemStack stack) {
						return fits(Menu.this.recipes, this.getContainerSlot(), stack);
					}

					@Override
					public int getMaxStackSize() {
						return this.getContainerSlot() < BOTTLES ? 1 : super.getMaxStackSize();
					}

					@Override
					public void onTake(Player player, ItemStack stack) {
						if (old instanceof PotionSlot) {
							// The game knows what counts as brewed.
							old.onTake(player, TinyItem.grow(stack));
						}
						super.onTake(player, stack);
					}
				};
				slot.index = old.index;
				this.slots.set(index, slot);
			}
		}

		@Override
		public ItemStack quickMoveStack(Player player, int index) {
			Slot slot = this.slots.get(index);
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) {
				return ItemStack.EMPTY;
			}
			ItemStack before = stack.copy();
			int inventory = FUEL + 1;
			boolean moved;
			if (index <= FUEL) {
				moved = this.moveItemStackTo(stack, inventory, this.slots.size(), true);
			} else {
				// Blaze powder goes to the fire first, and is an ingredient once that is full.
				moved = this.slots.get(FUEL).mayPlace(stack) && this.moveItemStackTo(stack, FUEL, FUEL + 1, false)
					|| this.slots.get(INGREDIENT).mayPlace(stack) && this.moveItemStackTo(stack, INGREDIENT, INGREDIENT + 1, false)
					|| this.slots.get(0).mayPlace(stack) && this.moveItemStackTo(stack, 0, BOTTLES, false);
			}
			if (!moved) {
				return ItemStack.EMPTY;
			}
			if (stack.isEmpty()) {
				slot.setByPlayer(ItemStack.EMPTY);
			} else {
				slot.setChanged();
			}
			slot.onTake(player, before);
			return before;
		}

		@Override
		public MenuType<?> getType() {
			return LittleStations.BREWING_MENU.get();
		}

		@Override
		public boolean stillValid(Player player) {
			return TinyFurnace.isStillThere(player, Blocks.BREWING_STAND, this.pixel) && (this.pixel == null || this.isIn(player.level(), this.pixel));
		}

		/** Not when it was broken and another one stands there now, as what is put in here would be lost. */
		private boolean isIn(Level level, PixelRegion at) {
			return level.getBlockEntity(at.pos()) instanceof PixelBlockEntity pixels
				&& pixels.stations().at(at.corner(), Blocks.BREWING_STAND.defaultBlockState()) == this.inside;
		}
	}
}
