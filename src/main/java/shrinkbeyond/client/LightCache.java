package shrinkbeyond.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

/** What the game remembers about the light around a block while it works out the shadows on it. */
public interface LightCache {
	int shrinkbeyond$lightAt(BlockState state, BlockAndTintGetter level, BlockPos pos);
}
