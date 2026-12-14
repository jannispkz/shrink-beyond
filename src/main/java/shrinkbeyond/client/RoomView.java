package shrinkbeyond.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.client.event.ModelEvent;
import shrinkbeyond.interact.Hideouts;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.size.TinySize;

/** What it takes to see the inside of a block. */
final class RoomView {
	private RoomView() {
	}

	static void register() {
		ModelEvent.ModifyBakingResult.BUS.addListener(event -> event.getResults().blockStateModels().replaceAll((state, model) ->
			TinyShapes.willBeRoom(state) || Hideouts.isHidingPlace(state) && !Hideouts.isDrawnAlone(state) ? new RoomModel(model) : model));
		// A head inside a block normally blacks out the screen, also one just over a field or a path.
		ScreenCovers.hideBlock(event ->
			TinySize.isTiny(event.getPlayer()) && (isHollow(event.getBlockSate()) || isOver(event.getPlayer(), event.getBlockSate(), event.getBlockPos())));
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
