package shrinkbeyond.play;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;

/**
 * What belongs to a little block without being one of its looks or in it: what is written on a sign, and for what holds
 * things the name an anvil gave it and which slots of a crafter are shut. It stays with a build that is picked up whole,
 * and comes back when digging it is undone.
 *
 * @param disabled the slots of a crafter that were shut, a bit for each
 */
public record LittleDetails(Block block, @Nullable LittleSigns.Writing writing, @Nullable Component name, int disabled) {
	private static final String KEY = "details";

	/** Those of the little blocks at these pixels, by the pixel they are. */
	static Map<BlockPos, LittleDetails> of(Level level, Iterable<BlockPos> pixels) {
		Map<BlockPos, LittleDetails> found = new HashMap<>();
		for (BlockPos at : pixels) {
			if (level.getBlockEntity(PixelLevel.blockOf(at)) instanceof PixelBlockEntity there) {
				LittleDetails details = there.details().get(indexOf(at));
				if (details != null) {
					found.put(at, details);
				}
			}
		}
		return found;
	}

	private static int indexOf(BlockPos pixel) {
		return PixelGrid.index(pixel.getX() & 15, pixel.getY() & 15, pixel.getZ() & 15);
	}

	/** Gives them back to the little block at this pixel. */
	void putBack(Level level, BlockPos at) {
		if (level.getBlockEntity(PixelLevel.blockOf(at)) instanceof PixelBlockEntity pixels) {
			this.putBack(pixels, indexOf(at));
		}
	}

	private void putBack(PixelBlockEntity pixels, int index) {
		if (!pixels.grid().get(index).is(this.block)) {
			return;
		}
		if (this.writing != null) {
			pixels.write(index, this.writing);
		}
		LittleContainer container = pixels.container(index);
		if (container != null) {
			container.take(this);
		}
	}

	/** The same thing with its name on it, when this is what the little block comes back as. */
	ItemStack named(ItemStack stack) {
		if (this.name != null && TinyItem.blockOf(stack) == this.block) {
			stack.set(DataComponents.CUSTOM_NAME, this.name);
		}
		return stack;
	}

	/** Keeps them with the pixels of a block that becomes an item. */
	static void save(CompoundTag pixels, Map<Integer, LittleDetails> all, PixelGrid grid, HolderLookup.Provider registries) {
		ListTag list = new ListTag();
		all.forEach((index, details) -> {
			if (!grid.get(index).is(details.block)) {
				return;
			}
			CompoundTag tag = new CompoundTag();
			tag.putInt("at", index);
			if (details.writing != null) {
				tag.put("sign", details.writing.save(registries));
			}
			if (details.name != null) {
				tag.putString("name", Component.Serializer.toJson(details.name, registries));
			}
			tag.putInt("disabled", details.disabled);
			list.add(tag);
		});
		if (!list.isEmpty()) {
			pixels.put(KEY, list);
		}
	}

	/** Puts back what {@link #save} kept, once the pixels are in the world again. */
	static void load(CompoundTag saved, PixelBlockEntity pixels, HolderLookup.Provider registries) {
		for (Tag entry : saved.getList(KEY, Tag.TAG_COMPOUND)) {
			CompoundTag tag = (CompoundTag) entry;
			int index = tag.getInt("at");
			new LittleDetails(
				pixels.grid().get(index).getBlock(),
				tag.contains("sign") ? LittleSigns.Writing.load(tag.getCompound("sign"), registries) : null,
				tag.contains("name") ? Component.Serializer.fromJson(tag.getString("name"), registries) : null,
				tag.getInt("disabled")
			).putBack(pixels, index);
		}
	}
}
