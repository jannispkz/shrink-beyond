package shrinkbeyond.depth;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

/** The gap has a part for every material someone got small on, and is made of that material there. */
public class GapMaterials extends SavedData {
	static final int WIDTH = 4096;
	/** In pixels. After this many it starts over, long before the end of the world. */
	static final int LENGTH = 16384;

	private static final Factory<GapMaterials> FACTORY = new Factory<>(GapMaterials::new, GapMaterials::load, null);

	private final List<BlockState> materials = new ArrayList<>();

	public static GapMaterials get(ServerLevel gap) {
		return gap.getDataStorage().computeIfAbsent(FACTORY, "shrinkbeyond_materials");
	}

	/** Where the part made of this material starts. */
	public int startOf(BlockState material) {
		int index = this.materials.indexOf(material);
		if (index < 0) {
			index = this.materials.size();
			this.materials.add(material);
			this.setDirty();
		}
		return index * WIDTH;
	}

	public BlockState at(int x) {
		int index = Math.floorDiv(x, WIDTH);
		return index >= 0 && index < this.materials.size() ? this.materials.get(index) : Blocks.STONE.defaultBlockState();
	}

	private static GapMaterials load(CompoundTag tag, HolderLookup.Provider registries) {
		GapMaterials loaded = new GapMaterials();
		ListTag materials = tag.getList("materials", Tag.TAG_COMPOUND);
		for (int i = 0; i < materials.size(); i++) {
			loaded.materials.add(NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), materials.getCompound(i)));
		}
		return loaded;
	}

	@Override
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		ListTag materials = new ListTag();
		this.materials.forEach(material -> materials.add(NbtUtils.writeBlockState(material)));
		tag.put("materials", materials);
		return tag;
	}
}
