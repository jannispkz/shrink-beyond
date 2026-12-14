package shrinkbeyond;

import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Something the mod remembers about a world, kept in a file next to the game's own. */
public abstract class WorldData extends SavedData {
	protected abstract CompoundTag save(CompoundTag tag);

	protected static <T extends WorldData> SavedDataType<T> type(String name, Supplier<T> fresh, Function<CompoundTag, T> load) {
		return new SavedDataType<>(ShrinkBeyond.id(name), fresh, CompoundTag.CODEC.xmap(saved -> load.apply(OldWorlds.update(saved)), WorldData::signed), null);
	}

	private static CompoundTag signed(WorldData data) {
		CompoundTag saved = data.save(new CompoundTag());
		OldWorlds.sign(saved);
		return saved;
	}
}
