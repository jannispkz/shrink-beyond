package shrinkbeyond.play;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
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
import net.minecraft.world.item.component.BrewingFuel;
import net.minecraft.world.item.crafting.BrewingInput;
import net.minecraft.world.item.crafting.BrewingRecipe;
import net.minecraft.world.item.crafting.PotionIngredient;
import net.minecraft.world.item.crafting.RecipeAccess;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipePropertySet;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BrewingStandBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.Saving;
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
	private RecipeAccess recipes;
	private final RecipeManager.CachedCheck<BrewingInput, BrewingRecipe> finder = RecipeManager.createCheck(RecipeType.BREWING);
	private int brewTime;
	private int brewFor = BREWING_TICKS;
	private int fuel;
	private int fuelFor = BREWS_PER_POWDER;
	/** How much faster than usual it brews with what it runs on. */
	private float speed = 1.0F;
	@Nullable
	private Item brewing;

	private final ContainerData data = new ContainerData() {
		@Override
		public int get(int index) {
			return switch (index) {
				case 0 -> TinyBrewing.this.brewTime;
				case 1 -> TinyBrewing.this.fuel;
				case 2 -> TinyBrewing.this.brewFor;
				default -> TinyBrewing.this.fuelFor;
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
	private static boolean fits(RecipeAccess recipes, int slot, ItemStack stack) {
		if (!TinyItem.isTiny(stack)) {
			return false;
		}
		ItemStack normal = TinyItem.grow(stack).copyWithCount(1);
		if (slot == FUEL) {
			return normal.has(DataComponents.BREWING_FUEL);
		}
		return slot == INGREDIENT ? recipes.propertySet(RecipePropertySet.BREWING_REAGENTS).test(normal) : PotionIngredient.isPotionInput(normal, recipes);
	}

	/** The brew of the ingredient and this bottle, or empty when they do not mix. */
	private ItemStack brew(ServerLevel level, ItemStack bottle) {
		ItemStack ingredient = this.getItem(INGREDIENT);
		if (!TinyItem.isTiny(ingredient) || bottle.isEmpty()) {
			return ItemStack.EMPTY;
		}
		BrewingInput input = new BrewingInput(TinyItem.grow(bottle), TinyItem.grow(ingredient));
		return this.finder.getRecipeFor(input, level).map(recipe -> TinyItem.shrink(recipe.value().assemble(input))).orElse(ItemStack.EMPTY);
	}

	private boolean canBrew(ServerLevel level) {
		for (int slot = 0; slot < BOTTLES; slot++) {
			if (!this.brew(level, this.getItem(slot)).isEmpty()) {
				return true;
			}
		}
		return false;
	}

	@Override
	public BlockState tick(ServerLevel level, PixelRegion pixel, BlockState state) {
		this.recipes = level.recipeAccess();
		ItemStack powder = this.getItem(FUEL);
		if (this.fuel <= 0 && fits(this.recipes, FUEL, powder)) {
			BrewingFuel kind = TinyItem.grow(powder).get(DataComponents.BREWING_FUEL);
			LootContext context = PixelStations.context(level, pixel, state, this);
			this.fuel = kind.uses().get(context, 0);
			this.fuelFor = this.fuel;
			this.speed = kind.speedMultiplier().get(context, 1.0F);
			powder.shrink(1);
			this.setChanged();
		}

		boolean canBrew = this.canBrew(level);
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
			this.brewTime = Mth.ceil(BREWING_TICKS / (this.speed > 0.0F ? this.speed : 1.0F));
			this.brewFor = this.brewTime;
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
			ItemStack brewed = this.brew(level, this.getItem(slot));
			if (!brewed.isEmpty()) {
				this.setItem(slot, brewed);
			}
		}
		ItemStack ingredient = this.getItem(INGREDIENT);
		// Dragon's breath leaves its bottle behind.
		ItemStack left = TinyItem.remainder(ingredient);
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
	public CompoundTag save(HolderGetter.Provider registries) {
		CompoundTag tag = Saving.items(registries, this.getItems());
		tag.putInt("brewing", this.brewTime);
		tag.putInt("brewing_for", this.brewFor);
		tag.putInt("fuel", this.fuel);
		tag.putInt("fuel_for", this.fuelFor);
		tag.putFloat("speed", this.speed);
		return tag;
	}

	@Override
	public void load(CompoundTag tag, HolderGetter.Provider registries) {
		Saving.items(registries, tag, this.getItems());
		this.brewTime = tag.getIntOr("brewing", 0);
		this.brewFor = tag.getIntOr("brewing_for", BREWING_TICKS);
		this.fuel = tag.getIntOr("fuel", 0);
		this.fuelFor = tag.getIntOr("fuel_for", BREWS_PER_POWDER);
		this.speed = tag.getFloatOr("speed", 1.0F);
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
		this.recipes = player.level().recipeAccess();
		player.openMenu(new SimpleMenuProvider((id, inventory, opener) -> new Menu(id, inventory, this, this.data, pixel), Component.translatable("container.brewing")));
	}

	/** The normal brewing screen, but its slots take tiny things. */
	static final class Menu extends BrewingStandMenu {
		@Nullable
		private final PixelRegion pixel;
		private final Container inside;
		private final RecipeAccess recipes;

		Menu(int id, Inventory inventory) {
			this(id, inventory, new SimpleContainer(5), new SimpleContainerData(4), null);
		}

		private Menu(int id, Inventory inventory, Container inside, ContainerData data, @Nullable PixelRegion pixel) {
			super(id, inventory, inside, data);
			this.pixel = pixel;
			this.inside = inside;
			this.recipes = inventory.player.level().recipeAccess();
			for (int index = 0; index <= FUEL; index++) {
				Slot old = this.slots.get(index);
				Slot slot = new Slot(inside, index, old.x, old.y, old.getSection()) {
					@Override
					public Identifier getNoItemIcon() {
						return old.getNoItemIcon();
					}

					@Override
					public Component getNarrationName() {
						return old.getNarrationName();
					}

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
