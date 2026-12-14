package shrinkbeyond.play;

import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Prediction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.item.component.Bees;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SelectableRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.giant.SkyItem;
import shrinkbeyond.pixel.PixelRegion;

/**
 * A stonecutter made of a single pixel. It cuts tiny things as a big one cuts normal ones, and it can cut one normal
 * thing into tiny ones: 64 of what stacks, 1 of what does not.
 */
public final class LittleStonecutter extends StonecutterMenu {
	private static final int TINY_PER_NORMAL = 64;
	private static final int INPUT = 0;
	private static final int RESULT = 1;
	private static final ResourceKey<Recipe<?>> CUT = ResourceKey.create(Registries.RECIPE, ShrinkBeyond.id("cut_tiny"));

	@Nullable
	private final PixelRegion pixel;
	/** The result slot of a big stonecutter, which does the using up. */
	private final Slot big;

	LittleStonecutter(int id, Inventory inventory, ContainerLevelAccess access, @Nullable PixelRegion pixel) {
		super(id, inventory, access);
		this.pixel = pixel;
		this.big = this.slots.get(RESULT);
		Slot result = new Slot(this.big.container, this.big.getContainerSlot(), this.big.x, this.big.y, this.big.getSection()) {
			@Override
			public boolean mayPlace(ItemStack stack) {
				return false;
			}

			@Override
			public void onTake(Player player, ItemStack taken) {
				// What does not fit in one stack, such as tiny pearls, goes straight into the pockets.
				ItemStack rest = ItemStack.EMPTY;
				if (LittleStonecutter.this.isCuttingTiny()) {
					ItemStack input = LittleStonecutter.this.slots.get(INPUT).getItem();
					rest = cut(input);
					rest.setCount(count(input) - rest.getCount());
				}
				LittleStonecutter.this.big.onTake(player, taken);
				give(player, rest);
			}
		};
		result.index = this.big.index;
		this.slots.set(RESULT, result);
	}

	@Override
	public MenuType<?> getType() {
		return LittleStations.STONECUTTER_MENU.get();
	}

	@Override
	public boolean stillValid(Player player) {
		return TinyFurnace.isStillThere(player, Blocks.STONECUTTER, this.pixel);
	}

	/** Whether this can be cut into tiny ones. Nothing that holds other things, or there is only one of. */
	public static boolean canCut(ItemStack stack) {
		return !stack.isEmpty() && !TinyItem.isTiny(stack) && !(stack.getItem() instanceof DugBlock) && !(stack.getItem() instanceof SkyItem)
			&& stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream().findAny().isEmpty()
			&& stack.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY).isEmpty()
			&& stack.getOrDefault(DataComponents.BEES, Bees.EMPTY).bees().isEmpty()
			&& stack.getOrDefault(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY).isEmpty()
			// Nor with someone in it, who could never get out of a tiny bucket.
			&& !(stack.getItem() instanceof MobBucketItem);
	}

	/** The first stack of what one of these is cut into. */
	private static ItemStack cut(ItemStack stack) {
		ItemStack tiny = TinyItem.shrink(stack.copyWithCount(1));
		tiny.setCount(Math.min(count(stack), tiny.getMaxStackSize()));
		return tiny;
	}

	/** How many tiny ones one of these is. */
	private static int count(ItemStack stack) {
		return stack.getMaxStackSize() > 1 ? TINY_PER_NORMAL : 1;
	}

	/** The cut to tiny ones, as one more choice in the list. */
	public static SelectableRecipe.SingleInputEntry<StonecutterRecipe> recipeFor(ItemStack stack) {
		Cut cut = new Cut(stack);
		return new SelectableRecipe.SingleInputEntry<>(cut.input(), new SelectableRecipe<>(cut.resultDisplay(), Optional.of(new RecipeHolder<>(CUT, cut))));
	}

	private boolean isCuttingTiny() {
		int chosen = this.getSelectedRecipeIndex();
		return chosen >= 0 && chosen < this.getVisibleRecipes().size()
			&& this.getVisibleRecipes().entries().get(chosen).recipe().recipe().filter(recipe -> recipe.value() instanceof Cut).isPresent()
			&& canCut(this.slots.get(INPUT).getItem());
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		Slot slot = this.slots.get(index);
		if (index == RESULT && slot.hasItem() && this.isCuttingTiny()) {
			ItemStack input = this.slots.get(INPUT).getItem();
			ItemStack all = cut(input);
			all.setCount(count(input));
			// All of it or nothing, so that none gets lost and shift clicking stops when the pockets are full.
			if (!hasRoom(player.getInventory(), all)) {
				return ItemStack.EMPTY;
			}
			ItemStack made = slot.getItem().copy();
			this.big.onTake(player, slot.getItem());
			give(player, all);
			this.broadcastChanges();
			return made;
		}
		// The game only moves in what a stonecutter has a recipe for.
		if (index > RESULT && canCut(slot.getItem())) {
			ItemStack before = slot.getItem().copy();
			if (this.moveItemStackTo(slot.getItem(), INPUT, RESULT, false)) {
				slot.setChanged();
				this.slots.get(INPUT).setChanged();
				return before;
			}
		}
		return super.quickMoveStack(player, index);
	}

	private static boolean hasRoom(Inventory inventory, ItemStack stack) {
		int room = inventory.getNonEquipmentItems().stream()
			.mapToInt(there -> there.isEmpty() ? stack.getMaxStackSize()
				: ItemStack.isSameItemSameComponents(there, stack) ? there.getMaxStackSize() - there.getCount() : 0)
			.sum();
		return room >= stack.getCount();
	}

	private static void give(Player player, ItemStack stack) {
		while (!player.level().isClientSide() && !stack.isEmpty()) {
			player.getInventory().placeItemBackInInventory(stack.split(stack.getMaxStackSize()), Prediction.SERVER_ONLY);
		}
	}

	private static final class Cut extends StonecutterRecipe {
		private Cut(ItemStack stack) {
			super(new Recipe.CommonInfo(false), Ingredient.of(stack.getItem()), ItemStackTemplate.fromNonEmptyStack(cut(stack)));
		}

		/** From what lies there now, which may be another one of the same with its own wear and enchantments. */
		@Override
		public ItemStack assemble(SingleRecipeInput input) {
			return canCut(input.item()) ? cut(input.item()) : ItemStack.EMPTY;
		}

		/** Not something to remember in a recipe book. */
		@Override
		public boolean isSpecial() {
			return true;
		}
	}
}
