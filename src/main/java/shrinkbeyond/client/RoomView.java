package shrinkbeyond.client;

import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RenderBlockScreenEffectEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import shrinkbeyond.interact.Hideouts;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.size.TinySize;

/** What it takes to see the inside of a block. */
final class RoomView {
	private RoomView() {
	}

	static void register(IEventBus modBus) {
		modBus.addListener((ModelEvent.ModifyBakingResult event) -> {
			for (Block block : BuiltInRegistries.BLOCK) {
				for (BlockState state : block.getStateDefinition().getPossibleStates()) {
					if (TinyShapes.willBeRoom(state) || Hideouts.isHidingPlace(state) && state.getRenderShape() == RenderShape.MODEL) {
						ModelResourceLocation location = BlockModelShaper.stateToModelLocation(state);
						event.getModels().computeIfPresent(location, (key, model) -> new RoomModel(model));
					}
				}
			}
		});
		// A head inside a block normally blacks out the screen.
		MinecraftForge.EVENT_BUS.addListener((RenderBlockScreenEffectEvent event) -> {
			if (event.getOverlayType() == RenderBlockScreenEffectEvent.OverlayType.BLOCK
				&& TinySize.isTiny(event.getPlayer())
				&& TinyShapes.of(event.getBlockState()) != null) {
				event.setCanceled(true);
			}
		});
	}
}
