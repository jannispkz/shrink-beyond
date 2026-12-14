package shrinkbeyond.play;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CampfireCookingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipePropertySet;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.Saving;
import shrinkbeyond.little.Littles;
import shrinkbeyond.pixel.PixelRegion;

/** The four tiny things that can cook on a campfire made of a single pixel. */
final class LittleCampfire implements LittleStation {
	private static final int PLACES = 4;

	private final Block block;
	private final Runnable changed;
	private final NonNullList<ItemStack> food = NonNullList.withSize(PLACES, ItemStack.EMPTY);
	private final int[] progress = new int[PLACES];
	private final int[] needed = new int[PLACES];

	LittleCampfire(Block block, Runnable changed) {
		this.block = block;
		this.changed = changed;
	}

	@Override
	public Block block() {
		return this.block;
	}

	List<ItemStack> food() {
		return this.food;
	}

	@Nullable
	private static RecipeHolder<CampfireCookingRecipe> recipeFor(ServerLevel level, ItemStack tiny) {
		SingleRecipeInput normal = new SingleRecipeInput(TinyItem.grow(tiny));
		return level.recipeAccess().getRecipeFor(RecipeType.CAMPFIRE_COOKING, normal, level).orElse(null);
	}

	static boolean cooks(Level level, ItemStack tiny) {
		return level.recipeAccess().propertySet(RecipePropertySet.CAMPFIRE_INPUT).test(TinyItem.grow(tiny));
	}

	/** Lays one of these on a free spot, and says whether there was one. */
	boolean lay(ServerLevel level, PixelRegion pixel, ItemStack tiny) {
		RecipeHolder<CampfireCookingRecipe> recipe = recipeFor(level, tiny);
		for (int i = 0; recipe != null && i < PLACES; i++) {
			if (this.food.get(i).isEmpty()) {
				this.food.set(i, tiny.copyWithCount(1));
				this.progress[i] = 0;
				this.needed[i] = recipe.value().cookingTime();
				this.show(level, pixel);
				return true;
			}
		}
		return false;
	}

	/** Saves what is on it, and lets everyone see it. */
	private void show(ServerLevel level, PixelRegion pixel) {
		this.changed.run();
		BlockState whole = level.getBlockState(pixel.pos());
		level.sendBlockUpdated(pixel.pos(), whole, whole, Block.UPDATE_CLIENTS);
	}

	@Override
	public BlockState tick(ServerLevel level, PixelRegion pixel, BlockState state) {
		boolean lit = state.getValue(CampfireBlock.LIT);
		for (int i = 0; i < PLACES; i++) {
			ItemStack raw = this.food.get(i);
			if (!lit) {
				this.progress[i] = Math.max(0, this.progress[i] - 2);
				continue;
			}
			if (raw.isEmpty()) {
				continue;
			}
			if (level.getRandom().nextInt(8) == 0) {
				Vec3 at = pixel.box().getCenter();
				double side = pixel.box().getXsize() * 0.3;
				level.sendParticles(Littles.SMOKE.get(), at.x + ((i & 1) == 0 ? -side : side), at.y, at.z + ((i & 2) == 0 ? -side : side), 1, 0.0, 0.0, 0.0, 0.0);
			}
			if (++this.progress[i] >= this.needed[i]) {
				RecipeHolder<CampfireCookingRecipe> recipe = recipeFor(level, raw);
				ItemStack cooked = recipe == null ? raw
					: TinyItem.shrink(recipe.value().assemble(new SingleRecipeInput(TinyItem.grow(raw))));
				this.food.set(i, ItemStack.EMPTY);
				TinyDrops.scatter(level, pixel, List.of(cooked));
				this.show(level, pixel);
			} else {
				this.changed.run();
			}
		}
		return state;
	}

	@Override
	public void spill(Level level, PixelRegion pixel) {
		TinyDrops.scatter(level, pixel, new ArrayList<>(this.food.stream().filter(stack -> !stack.isEmpty()).toList()));
		this.food.clear();
	}

	@Override
	public CompoundTag save(HolderGetter.Provider registries) {
		CompoundTag tag = Saving.items(registries, this.food);
		tag.putIntArray("progress", this.progress);
		tag.putIntArray("needed", this.needed);
		return tag;
	}

	@Override
	public void load(CompoundTag tag, HolderGetter.Provider registries) {
		Saving.items(registries, tag, this.food);
		System.arraycopy(Arrays.copyOf(tag.getIntArray("progress").orElseGet(() -> new int[0]), PLACES), 0, this.progress, 0, PLACES);
		System.arraycopy(Arrays.copyOf(tag.getIntArray("needed").orElseGet(() -> new int[0]), PLACES), 0, this.needed, 0, PLACES);
	}
}
