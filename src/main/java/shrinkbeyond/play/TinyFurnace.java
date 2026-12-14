package shrinkbeyond.play;

import java.util.List;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.recipebook.ServerPlaceRecipe;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.BlastFurnaceMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.FurnaceFuelSlot;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.FurnaceResultSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.SmokerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.providers.number.floats.ResolvableFloat;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.Saving;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.size.TinyOrbs;

/**
 * What is in a furnace, smoker or blast furnace made of a single pixel. It smelts and burns tiny things, as fast as a
 * normal one does normal ones.
 */
public final class TinyFurnace extends SimpleContainer {
	private static final int INPUT = 0;
	private static final int FUEL = 1;
	private static final int OUTPUT = 2;
	private static final int COOKING_TICKS = 200;
	/** Smelting a tiny thing teaches this much less than smelting a normal one. */
	private static final float TINY_PER_NORMAL = 64.0F;

	private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, ShrinkBeyond.ID);
	public static final RegistryObject<MenuType<FurnaceMenu>> MENU = MENUS.register(
		"tiny_furnace", () -> IForgeMenuType.create((id, inventory, data) -> new Menu(id, inventory))
	);
	public static final RegistryObject<MenuType<SmokerMenu>> SMOKER_MENU = MENUS.register(
		"tiny_smoker", () -> IForgeMenuType.create((id, inventory, data) -> new Smoking(id, inventory))
	);
	public static final RegistryObject<MenuType<BlastFurnaceMenu>> BLAST_MENU = MENUS.register(
		"tiny_blast_furnace", () -> IForgeMenuType.create((id, inventory, data) -> new Blasting(id, inventory))
	);

	private final Runnable changed;
	private int litTime;
	private int litDuration;
	private int progress;
	private int cookingTime = COOKING_TICKS;
	/** How much faster than usual what burns in it cooks. */
	private float speed = 1.0F;
	/** How many times each recipe was used since the last time something was taken out, which is worth experience. */
	private final CompoundTag used = new CompoundTag();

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

	public static void register(BusGroup group) {
		MENUS.register(group);
	}

	public static boolean isOne(BlockState state) {
		return state.getBlock() instanceof AbstractFurnaceBlock;
	}

	/** The recipes this kind of furnace knows. */
	static RecipeType<? extends AbstractCookingRecipe> recipesOf(Block block) {
		return block == Blocks.SMOKER ? RecipeType.SMOKING : block == Blocks.BLAST_FURNACE ? RecipeType.BLASTING : RecipeType.SMELTING;
	}

	/** Whether a furnace takes this as fuel. */
	static boolean burns(ItemStack normal) {
		return normal.has(DataComponents.COOKING_FUEL) || ForgeEventFactory.getItemBurnTime(normal, 0, RecipeType.SMELTING) > 0;
	}

	/** Sets it alight with this, for as long and as hot as a big one of its kind burns with a normal one. */
	private void light(ServerLevel level, PixelRegion pixel, BlockState state, ItemStack fuel) {
		ItemStack normal = TinyItem.grow(fuel);
		LootContext context = PixelStations.context(level, pixel, state, this);
		int time = ResolvableInt.getFromItem(normal, DataComponents.COOKING_FUEL, CookingFuel::burnTime, context, 0);
		this.litTime = ForgeEventFactory.getItemBurnTime(normal, time, recipesOf(state.getBlock()));
		this.litDuration = this.litTime;
		float speed = ResolvableFloat.getFromItem(normal, DataComponents.COOKING_FUEL, CookingFuel::speedMultiplier, context, 1.0F);
		this.speed = speed > 0.0F ? speed : 1.0F;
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

	/** One tick of burning and smelting in a furnace of this kind. */
	public void tick(ServerLevel level, PixelRegion pixel, BlockState state) {
		boolean wasLit = this.isLit();
		int before = this.progress;
		if (wasLit) {
			this.litTime--;
		}

		ItemStack input = this.getItem(INPUT);
		ItemStack result = ItemStack.EMPTY;
		RecipeHolder<? extends AbstractCookingRecipe> recipe = null;
		if (TinyItem.isTiny(input)) {
			SingleRecipeInput normal = new SingleRecipeInput(TinyItem.grow(input));
			recipe = recipeFor(level, state.getBlock(), normal);
			if (recipe != null) {
				this.cookingTime = Mth.ceil(recipe.value().cookingTime() / this.speed);
				result = TinyItem.shrink(recipe.value().assemble(normal));
			}
		}
		boolean canSmelt = !result.isEmpty() && this.hasRoomFor(result);

		ItemStack fuel = this.getItem(FUEL);
		if (!this.isLit() && canSmelt && TinyItem.isTiny(fuel)) {
			this.light(level, pixel, state, fuel);
			if (this.isLit()) {
				ItemStack rest = TinyItem.remainder(fuel);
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
				// The water out of a sponge runs into an empty bucket.
				if (TinyItem.grow(input).is(Items.WET_SPONGE) && isTinyBucket(this.getItem(FUEL)) && this.getItem(FUEL).getCount() == 1) {
					this.setItem(FUEL, TinyItem.shrink(new ItemStack(Items.WATER_BUCKET)));
				}
				input.shrink(1);
				String id = recipe.id().identifier().toString();
				this.used.putInt(id, this.used.getIntOr(id, 0) + 1);
			}
		} else {
			this.progress = canSmelt ? Math.max(0, this.progress - 2) : 0;
		}
		if (wasLit || this.isLit() || before != this.progress) {
			this.setChanged();
		}
	}

	@Nullable
	@SuppressWarnings("unchecked")
	private static RecipeHolder<? extends AbstractCookingRecipe> recipeFor(ServerLevel level, Block block, SingleRecipeInput input) {
		RecipeType<AbstractCookingRecipe> type = (RecipeType<AbstractCookingRecipe>) recipesOf(block);
		return level.recipeAccess().getRecipeFor(type, input, level).orElse(null);
	}

	private boolean hasRoomFor(ItemStack result) {
		ItemStack output = this.getItem(OUTPUT);
		return output.isEmpty()
			|| ItemStack.isSameItemSameComponents(output, result) && output.getCount() + result.getCount() <= output.getMaxStackSize();
	}

	/** Hands out the experience for everything smelted so far, a tiny share for each, and the recipes with it. */
	private void giveExperience(ServerLevel level, Vec3 at, @Nullable ServerPlayer player) {
		for (String id : this.used.keySet()) {
			level.recipeAccess().byKey(ResourceKey.create(Registries.RECIPE, Identifier.parse(id))).ifPresent(recipe -> {
				if (recipe.value() instanceof AbstractCookingRecipe cooking) {
					float worth = this.used.getIntOr(id, 0) * cooking.experience() / TINY_PER_NORMAL;
					int whole = Mth.floor(worth);
					TinyOrbs.award(level, at, level.getRandom().nextFloat() < worth - whole ? whole + 1 : whole);
					if (player != null) {
						player.awardRecipes(List.of(recipe));
					}
				}
			});
		}
		List.copyOf(this.used.keySet()).forEach(this.used::remove);
	}

	public CompoundTag save(HolderGetter.Provider registries) {
		CompoundTag tag = Saving.items(registries, this.getItems());
		tag.putInt("lit", this.litTime);
		tag.putInt("lit_for", this.litDuration);
		tag.putInt("progress", this.progress);
		tag.putFloat("speed", this.speed);
		tag.put("used", this.used.copy());
		return tag;
	}

	public void load(CompoundTag tag, HolderGetter.Provider registries) {
		Saving.items(registries, tag, this.getItems());
		this.litTime = tag.getIntOr("lit", 0);
		this.litDuration = tag.getIntOr("lit_for", 0);
		this.progress = tag.getIntOr("progress", 0);
		this.speed = tag.getFloatOr("speed", 1.0F);
		CompoundTag used = tag.getCompoundOrEmpty("used");
		used.keySet().forEach(id -> this.used.putInt(id, used.getIntOr(id, 0)));
	}

	/** Everything in it falls to the floor, when the furnace is gone. */
	public void spill(Level level, PixelRegion pixel) {
		List<ItemStack> inside = this.removeAllItems().stream().filter(stack -> !stack.isEmpty()).toList();
		TinyDrops.scatter(level, pixel, inside);
		if (level instanceof ServerLevel server) {
			this.giveExperience(server, pixel.box().getCenter(), null);
		}
	}

	public void open(Player player, PixelRegion pixel) {
		PixelGrid grid = Pixels.read(player.level(), pixel.pos());
		Block block = grid == null ? Blocks.FURNACE : grid.get(pixel.corner()).getBlock();
		player.openMenu(new SimpleMenuProvider(
			(id, inventory, opener) -> {
				if (block == Blocks.SMOKER) {
					return new Smoking(id, inventory, this, pixel);
				}
				return block == Blocks.BLAST_FURNACE ? new Blasting(id, inventory, this, pixel) : new Menu(id, inventory, this, pixel);
			},
			block.getName()
		));
	}

	/** Takes the place of the output slot, to hand out the experience when something is taken. */
	private static Slot result(Player player, Slot old, TinyFurnace furnace) {
		Slot slot = new FurnaceResultSlot(player, furnace, OUTPUT, old.x, old.y) {
			@Override
			protected void checkTakeAchievements(ItemStack stack) {
				super.checkTakeAchievements(stack);
				if (player instanceof ServerPlayer serverPlayer) {
					furnace.giveExperience(serverPlayer.level(), serverPlayer.position(), serverPlayer);
				}
			}
		};
		slot.index = old.index;
		return slot;
	}

	/** Takes the place of the fuel slot, which also takes one empty bucket. */
	private static Slot fuel(AbstractFurnaceMenu menu, Slot old) {
		Slot slot = new FurnaceFuelSlot(menu, old.container, FUEL, old.x, old.y) {
			@Override
			public boolean mayPlace(ItemStack stack) {
				return isTinyBucket(stack) || super.mayPlace(stack) && TinyItem.isTiny(stack);
			}

			@Override
			public int getMaxStackSize(ItemStack stack) {
				return isTinyBucket(stack) ? 1 : super.getMaxStackSize(stack);
			}
		};
		slot.index = old.index;
		return slot;
	}

	static boolean isTinyBucket(ItemStack stack) {
		return TinyItem.isTiny(stack) && TinyItem.grow(stack).is(Items.BUCKET);
	}

	/** Whether the screen of a little block may stay open. The client knows no pixel and takes the server's word. */
	static boolean isStillThere(Player player, Block block, @Nullable PixelRegion pixel) {
		if (pixel == null) {
			return true;
		}
		PixelGrid grid = Pixels.read(player.level(), pixel.pos());
		return grid != null && grid.get(pixel.corner()).is(block) && PixelActions.canReach(player, pixel);
	}

	/** Not when it was broken and another one stands there now, as what is put in here would be lost. */
	private boolean isIn(Level level, PixelRegion pixel) {
		return level.getBlockEntity(pixel.pos()) instanceof PixelBlockEntity pixels && pixels.furnace(pixel.corner()) == this;
	}

	private static boolean isTinyFuel(ItemStack stack) {
		return TinyItem.isTiny(stack) && burns(TinyItem.grow(stack));
	}

	/** The recipe book counts what lies in it as the normal things recipes know. */
	@Override
	public void fillStackedContents(StackedItemContents contents) {
		this.getItems().forEach(stack -> contents.accountStack(TinyItem.grow(stack)));
	}

	/** The recipe book puts the things for a recipe in, as the game does it, which only knows big things. */
	@SuppressWarnings("unchecked")
	private static RecipeBookMenu.PostPlaceAction layOut(
		AbstractFurnaceMenu menu, boolean all, boolean mayDrop, RecipeHolder<?> recipe, ServerLevel level, Inventory inventory
	) {
		List<Slot> toClear = List.of(menu.getSlot(INPUT), menu.getSlot(OUTPUT));
		return ServerPlaceRecipe.placeRecipe(new ServerPlaceRecipe.CraftingMenuAccess<AbstractCookingRecipe>() {
			@Override
			public void fillCraftSlotsStackedContents(StackedItemContents contents) {
				menu.fillCraftSlotsStackedContents(contents);
			}

			@Override
			public void clearCraftingContent() {
				toClear.forEach(slot -> slot.set(ItemStack.EMPTY));
			}

			@Override
			public boolean recipeMatches(RecipeHolder<AbstractCookingRecipe> holder) {
				return holder.value().matches(new SingleRecipeInput(TinyItem.grow(menu.getSlot(INPUT).getItem())), level);
			}
		}, 1, 1, List.of(menu.getSlot(INPUT)), toClear, inventory, (RecipeHolder<AbstractCookingRecipe>) recipe, all, mayDrop);
	}

	/** Marks the menus of little furnaces of all three kinds. */
	public interface Little {
	}

	public static final class Menu extends FurnaceMenu implements Little {
		@Nullable
		private final TinyFurnace furnace;
		@Nullable
		private final PixelRegion pixel;

		private Menu(int id, Inventory inventory) {
			super(id, inventory);
			this.furnace = null;
			this.pixel = null;
			this.slots.set(FUEL, fuel(this, this.slots.get(FUEL)));
		}

		private Menu(int id, Inventory inventory, TinyFurnace furnace, PixelRegion pixel) {
			super(id, inventory, furnace, furnace.data);
			this.furnace = furnace;
			this.pixel = pixel;
			this.slots.set(FUEL, fuel(this, this.slots.get(FUEL)));
			this.slots.set(OUTPUT, result(inventory.player, this.slots.get(OUTPUT), furnace));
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
			return isTinyFuel(stack);
		}

		@Override
		public RecipeBookMenu.PostPlaceAction handlePlacement(boolean all, boolean mayDrop, RecipeHolder<?> recipe, ServerLevel level, Inventory inventory) {
			return layOut(this, all, mayDrop, recipe, level, inventory);
		}

		@Override
		public boolean stillValid(Player player) {
			return isStillThere(player, Blocks.FURNACE, this.pixel) && (this.furnace == null || this.furnace.isIn(player.level(), this.pixel));
		}
	}

	private static final class Smoking extends SmokerMenu implements Little {
		@Nullable
		private final TinyFurnace furnace;
		@Nullable
		private final PixelRegion pixel;

		private Smoking(int id, Inventory inventory) {
			super(id, inventory);
			this.furnace = null;
			this.pixel = null;
			this.slots.set(FUEL, fuel(this, this.slots.get(FUEL)));
		}

		private Smoking(int id, Inventory inventory, TinyFurnace furnace, PixelRegion pixel) {
			super(id, inventory, furnace, furnace.data);
			this.furnace = furnace;
			this.pixel = pixel;
			this.slots.set(FUEL, fuel(this, this.slots.get(FUEL)));
			this.slots.set(OUTPUT, result(inventory.player, this.slots.get(OUTPUT), furnace));
		}

		@Override
		public MenuType<?> getType() {
			return SMOKER_MENU.get();
		}

		@Override
		protected boolean canSmelt(ItemStack stack) {
			return TinyItem.isTiny(stack) && super.canSmelt(TinyItem.grow(stack));
		}

		@Override
		protected boolean isFuel(ItemStack stack) {
			return isTinyFuel(stack);
		}

		@Override
		public RecipeBookMenu.PostPlaceAction handlePlacement(boolean all, boolean mayDrop, RecipeHolder<?> recipe, ServerLevel level, Inventory inventory) {
			return layOut(this, all, mayDrop, recipe, level, inventory);
		}

		@Override
		public boolean stillValid(Player player) {
			return isStillThere(player, Blocks.SMOKER, this.pixel) && (this.furnace == null || this.furnace.isIn(player.level(), this.pixel));
		}
	}

	private static final class Blasting extends BlastFurnaceMenu implements Little {
		@Nullable
		private final TinyFurnace furnace;
		@Nullable
		private final PixelRegion pixel;

		private Blasting(int id, Inventory inventory) {
			super(id, inventory);
			this.furnace = null;
			this.pixel = null;
			this.slots.set(FUEL, fuel(this, this.slots.get(FUEL)));
		}

		private Blasting(int id, Inventory inventory, TinyFurnace furnace, PixelRegion pixel) {
			super(id, inventory, furnace, furnace.data);
			this.furnace = furnace;
			this.pixel = pixel;
			this.slots.set(FUEL, fuel(this, this.slots.get(FUEL)));
			this.slots.set(OUTPUT, result(inventory.player, this.slots.get(OUTPUT), furnace));
		}

		@Override
		public MenuType<?> getType() {
			return BLAST_MENU.get();
		}

		@Override
		protected boolean canSmelt(ItemStack stack) {
			return TinyItem.isTiny(stack) && super.canSmelt(TinyItem.grow(stack));
		}

		@Override
		protected boolean isFuel(ItemStack stack) {
			return isTinyFuel(stack);
		}

		@Override
		public RecipeBookMenu.PostPlaceAction handlePlacement(boolean all, boolean mayDrop, RecipeHolder<?> recipe, ServerLevel level, Inventory inventory) {
			return layOut(this, all, mayDrop, recipe, level, inventory);
		}

		@Override
		public boolean stillValid(Player player) {
			return isStillThere(player, Blocks.BLAST_FURNACE, this.pixel) && (this.furnace == null || this.furnace.isIn(player.level(), this.pixel));
		}
	}
}
