package shrinkbeyond.play;

import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.BlastFurnaceMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.FurnaceFuelSlot;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.FurnaceResultSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.SmokerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;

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

	public static void register(IEventBus bus) {
		MENUS.register(bus);
	}

	public static boolean isOne(BlockState state) {
		return state.getBlock() instanceof AbstractFurnaceBlock;
	}

	/** The recipes this kind of furnace knows. */
	static RecipeType<? extends AbstractCookingRecipe> recipesOf(Block block) {
		return block == Blocks.SMOKER ? RecipeType.SMOKING : block == Blocks.BLAST_FURNACE ? RecipeType.BLASTING : RecipeType.SMELTING;
	}

	/** Smokers and blast furnaces work twice as fast, and burn through their fuel twice as fast. */
	private static int burnTime(Block block, ItemStack fuel) {
		int time = ForgeHooks.getBurnTime(TinyItem.grow(fuel), recipesOf(block));
		return block == Blocks.FURNACE ? time : time / 2;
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
	public void tick(ServerLevel level, Block block) {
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
			recipe = recipeFor(level, block, normal);
			if (recipe != null) {
				this.cookingTime = recipe.value().getCookingTime();
				result = TinyItem.shrink(recipe.value().assemble(normal, level.registryAccess()));
			}
		}
		boolean canSmelt = !result.isEmpty() && this.hasRoomFor(result);

		ItemStack fuel = this.getItem(FUEL);
		if (!this.isLit() && canSmelt && TinyItem.isTiny(fuel)) {
			this.litTime = burnTime(block, fuel);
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
				// The water out of a sponge runs into an empty bucket.
				if (TinyItem.grow(input).is(Items.WET_SPONGE) && isTinyBucket(this.getItem(FUEL)) && this.getItem(FUEL).getCount() == 1) {
					this.setItem(FUEL, TinyItem.shrink(new ItemStack(Items.WATER_BUCKET)));
				}
				input.shrink(1);
				String id = recipe.id().toString();
				this.used.putInt(id, this.used.getInt(id) + 1);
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
	private static RecipeHolder<? extends AbstractCookingRecipe> recipeFor(Level level, Block block, SingleRecipeInput input) {
		RecipeType<AbstractCookingRecipe> type = (RecipeType<AbstractCookingRecipe>) recipesOf(block);
		return level.getRecipeManager().getRecipeFor(type, input, level).orElse(null);
	}

	private boolean hasRoomFor(ItemStack result) {
		ItemStack output = this.getItem(OUTPUT);
		return output.isEmpty()
			|| ItemStack.isSameItemSameComponents(output, result) && output.getCount() + result.getCount() <= output.getMaxStackSize();
	}

	/** Hands out the experience for everything smelted so far, a tiny share for each, and the recipes with it. */
	private void giveExperience(ServerLevel level, Vec3 at, @Nullable ServerPlayer player) {
		for (String id : this.used.getAllKeys()) {
			level.getRecipeManager().byKey(ResourceLocation.parse(id)).ifPresent(recipe -> {
				if (recipe.value() instanceof AbstractCookingRecipe cooking) {
					float worth = this.used.getInt(id) * cooking.getExperience() / TINY_PER_NORMAL;
					int whole = Mth.floor(worth);
					ExperienceOrb.award(level, at, level.random.nextFloat() < worth - whole ? whole + 1 : whole);
					if (player != null) {
						player.awardRecipes(List.of(recipe));
					}
				}
			});
		}
		List.copyOf(this.used.getAllKeys()).forEach(this.used::remove);
	}

	public CompoundTag save(HolderLookup.Provider registries) {
		CompoundTag tag = ContainerHelper.saveAllItems(new CompoundTag(), this.getItems(), registries);
		tag.putInt("lit", this.litTime);
		tag.putInt("lit_for", this.litDuration);
		tag.putInt("progress", this.progress);
		tag.put("used", this.used.copy());
		return tag;
	}

	public void load(CompoundTag tag, HolderLookup.Provider registries) {
		ContainerHelper.loadAllItems(tag, this.getItems(), registries);
		this.litTime = tag.getInt("lit");
		this.litDuration = tag.getInt("lit_for");
		this.progress = tag.getInt("progress");
		CompoundTag used = tag.getCompound("used");
		used.getAllKeys().forEach(id -> this.used.putInt(id, used.getInt(id)));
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
					furnace.giveExperience(serverPlayer.serverLevel(), serverPlayer.position(), serverPlayer);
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
		return TinyItem.isTiny(stack) && ForgeHooks.getBurnTime(TinyItem.grow(stack), RecipeType.SMELTING) > 0;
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
		public boolean recipeMatches(RecipeHolder<AbstractCookingRecipe> recipe) {
			return recipe.value().matches(new SingleRecipeInput(TinyItem.grow(this.getSlot(INPUT).getItem())), this.level);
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
		public boolean recipeMatches(RecipeHolder<AbstractCookingRecipe> recipe) {
			return recipe.value().matches(new SingleRecipeInput(TinyItem.grow(this.getSlot(INPUT).getItem())), this.level);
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
		public boolean recipeMatches(RecipeHolder<AbstractCookingRecipe> recipe) {
			return recipe.value().matches(new SingleRecipeInput(TinyItem.grow(this.getSlot(INPUT).getItem())), this.level);
		}

		@Override
		public boolean stillValid(Player player) {
			return isStillThere(player, Blocks.BLAST_FURNACE, this.pixel) && (this.furnace == null || this.furnace.isIn(player.level(), this.pixel));
		}
	}
}
