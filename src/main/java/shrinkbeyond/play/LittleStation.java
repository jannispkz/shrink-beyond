package shrinkbeyond.play;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import shrinkbeyond.pixel.PixelRegion;

/** What a little station other than a furnace keeps, and does as time passes. */
interface LittleStation {
	/** The block this is the inside of. */
	Block block();

	/** One tick in the station, which looks like this, and how it looks after it. */
	BlockState tick(ServerLevel level, PixelRegion pixel, BlockState state);

	/** Everything in it falls out, when the station is gone. */
	default void spill(Level level, PixelRegion pixel) {
	}

	CompoundTag save(HolderLookup.Provider registries);

	void load(CompoundTag tag, HolderLookup.Provider registries);
}
