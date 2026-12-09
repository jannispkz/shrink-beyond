package shrinkbeyond.client;

import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.ShrinkBeyond;

/**
 * Grass and the like are only a layer on top of dirt, and something one pixel big has no room for layers. As a tiny item
 * or a little block they are grown over on every side.
 */
public final class TurfModels {
	private static final Map<Block, ModelResourceLocation> MODELS = Map.of(
		Blocks.GRASS_BLOCK, model("grass_block"),
		Blocks.PODZOL, model("podzol"),
		Blocks.MYCELIUM, model("mycelium"),
		Blocks.CRIMSON_NYLIUM, model("crimson_nylium"),
		Blocks.WARPED_NYLIUM, model("warped_nylium")
	);

	private TurfModels() {
	}

	private static ModelResourceLocation model(String name) {
		return new ModelResourceLocation(ShrinkBeyond.id("block/turf/" + name), "standalone");
	}

	static void register(IEventBus modBus) {
		modBus.addListener((ModelEvent.RegisterAdditional event) -> MODELS.values().forEach(event::register));
	}

	/** The all over version of this block, or null when it looks the same on every side anyway or is something else. */
	@Nullable
	public static BakedModel of(@Nullable Block block) {
		ModelResourceLocation location = block == null ? null : MODELS.get(block);
		return location == null ? null : Minecraft.getInstance().getModelManager().getModel(location);
	}
}
