package shrinkbeyond.client;

import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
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
		// A head inside a block normally blacks out the screen, also one just over a field or a path.
		MinecraftForge.EVENT_BUS.addListener((RenderBlockScreenEffectEvent event) -> {
			if (event.getOverlayType() == RenderBlockScreenEffectEvent.OverlayType.BLOCK
				&& TinySize.isTiny(event.getPlayer())
				&& (isHollow(event.getBlockState()) || isOver(event.getPlayer(), event.getBlockState(), event.getBlockPos()))) {
				event.setCanceled(true);
			}
		});
	}

	private static boolean isHollow(BlockState state) {
		VoxelShape shape = TinyShapes.of(state);
		return shape != null && !Block.isShapeFullBlock(shape);
	}

	/** Whether someone looks over the top of a block that is a bit lower than a whole one. */
	private static boolean isOver(Player player, BlockState state, BlockPos pos) {
		return player.getEyeY() >= pos.getY() + state.getShape(player.level(), pos).max(Direction.Axis.Y);
	}
}
