package shrinkbeyond.play;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CopperGolemStatueBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.PotDecorations;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.Saving;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;

/**
 * What the little banners, heads, pots, hives, statues and lecterns in one block of pixels keep, by the pixel they are. For a
 * lectern that is the book on it, for the others it is the item they are, with its patterns, name and the like.
 */
public final class PixelKeepsakes {
	private static final String KEY = "keepsakes";

	static final class Keepsake {
		private Block block;
		/** A normal sized one of the block, or the tiny book on a lectern. */
		ItemStack item;
		/** The page a lectern is open at. */
		int page;
		/** How it comes apart, when somebody digs it: set just before it goes. */
		boolean shattered;
		boolean forgotten;

		private Keepsake(Block block, ItemStack item) {
			this.block = block;
			this.item = item;
		}

		/** Whether this is still what is there. A statue that weathers, or is scraped or waxed, is another block but the same one. */
		private boolean stays(BlockState state) {
			if (this.block instanceof CopperGolemStatueBlock && state.getBlock() instanceof CopperGolemStatueBlock && !state.is(this.block)) {
				this.block = state.getBlock();
				this.item = this.item.transmuteCopy(this.block);
			}
			return state.is(this.block);
		}
	}

	private final Map<Integer, Keepsake> keepsakes = new HashMap<>();
	private final Runnable changed;

	public PixelKeepsakes(Runnable changed) {
		this.changed = changed;
	}

	/** What the little block at this pixel keeps, which looks like this, or null when it is none of these. */
	@Nullable
	Keepsake at(int index, BlockState state) {
		Keepsake keepsake = this.keepsakes.get(index);
		if (keepsake != null && keepsake.stays(state)) {
			return keepsake;
		}
		if (!LittleKeepsakes.keeps(state)) {
			return null;
		}
		Block block = state.getBlock();
		keepsake = new Keepsake(block, block instanceof LecternBlock ? ItemStack.EMPTY : new ItemStack(block));
		this.keepsakes.put(index, keepsake);
		return keepsake;
	}

	void changed() {
		this.changed.run();
	}

	/** What there is to see of the one at this pixel, or nothing. */
	public ItemStack shown(int index) {
		Keepsake keepsake = this.keepsakes.get(index);
		return keepsake == null ? ItemStack.EMPTY : keepsake.item;
	}

	/** Gives every one in here what it is, so that none that goes leaves nothing behind. */
	public void furnish(PixelGrid grid) {
		if (grid.hasKeepsakes()) {
			for (int i = 0; i < PixelGrid.VOLUME; i++) {
				if (grid.pixel(i).isBuilt()) {
					this.at(i, grid.get(i));
				}
			}
		}
	}

	/** Lets go of what is kept at pixels that are not there any more, or at all of them. */
	public void spill(boolean all, Level level, BlockPos pos, PixelGrid grid) {
		this.keepsakes.entrySet().removeIf(entry -> {
			Keepsake keepsake = entry.getValue();
			if (!all && keepsake.stays(grid.get(entry.getKey()))) {
				return false;
			}
			PixelRegion pixel = new PixelRegion(pos, entry.getKey(), 1);
			if (keepsake.shattered) {
				PotDecorations sides = keepsake.item.getOrDefault(DataComponents.POT_DECORATIONS, PotDecorations.EMPTY);
				for (Optional<ItemStackTemplate> side : List.of(sides.back(), sides.left(), sides.right(), sides.front())) {
					// What it was not told about is a brick.
					TinyDrops.scatter(level, pixel, List.of(TinyItem.shrink(side.map(ItemStackTemplate::create).orElseGet(() -> new ItemStack(Items.BRICK)))));
				}
			} else if (!keepsake.forgotten && !keepsake.item.isEmpty()) {
				TinyDrops.scatter(level, pixel, List.of(TinyItem.shrink(keepsake.item)));
			}
			return true;
		});
	}

	public void clear() {
		this.keepsakes.clear();
	}

	public void save(CompoundTag tag, HolderGetter.Provider registries) {
		ListTag list = new ListTag();
		this.keepsakes.forEach((index, keepsake) -> {
			CompoundTag saved = new CompoundTag();
			saved.putInt("at", index);
			saved.putString("block", BuiltInRegistries.BLOCK.getKey(keepsake.block).toString());
			saved.put("item", Saving.item(registries, keepsake.item));
			saved.putInt("page", keepsake.page);
			list.add(saved);
		});
		if (!list.isEmpty()) {
			tag.put(KEY, list);
		}
	}

	public void load(CompoundTag tag, HolderGetter.Provider registries) {
		this.keepsakes.clear();
		for (Tag entry : tag.getListOrEmpty(KEY)) {
			CompoundTag saved = (CompoundTag) entry;
			Keepsake keepsake = new Keepsake(
				BuiltInRegistries.BLOCK.getValue(Identifier.parse(saved.getStringOr("block", ""))),
				Saving.item(registries, saved.getCompoundOrEmpty("item"))
			);
			keepsake.page = saved.getIntOr("page", 0);
			this.keepsakes.put(saved.getIntOr("at", 0), keepsake);
		}
	}

	/** Players only need to see banners, heads, pots and statues. What is written in a book comes with its screen. */
	public void forClient(CompoundTag tag) {
		tag.getListOrEmpty(KEY).removeIf(saved -> ((CompoundTag) saved).getStringOr("block", "").endsWith("lectern"));
	}
}
