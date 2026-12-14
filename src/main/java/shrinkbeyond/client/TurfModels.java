package shrinkbeyond.client;

import java.util.Map;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.Nullable;

/**
 * Grass and the like are only a layer on top of dirt, and something one pixel big has no room for layers. As a tiny item
 * or a little block they are grown over on every side.
 */
final class TurfModels {
	private static final Map<Block, ExtraModels> MODELS = Map.of(
		Blocks.GRASS_BLOCK, ExtraModels.TURF_GRASS_BLOCK,
		Blocks.PODZOL, ExtraModels.TURF_PODZOL,
		Blocks.MYCELIUM, ExtraModels.TURF_MYCELIUM,
		Blocks.CRIMSON_NYLIUM, ExtraModels.TURF_CRIMSON_NYLIUM,
		Blocks.WARPED_NYLIUM, ExtraModels.TURF_WARPED_NYLIUM
	);

	private TurfModels() {
	}

	/** The all over version of this block, or null when it looks the same on every side anyway or is something else. */
	@Nullable
	static BlockStateModel of(@Nullable Block block) {
		ExtraModels look = block == null ? null : MODELS.get(block);
		return look == null ? null : look.model();
	}
}
