package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.interact.Fixtures;

/** A powered or activator rail without redstone stays off, and passes nothing on. */
@Mixin(PoweredRailBlock.class)
abstract class FixturePoweredRailMixin {
	@Inject(method = "updateState", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$stayOff(BlockState state, Level level, BlockPos pos, Block from, CallbackInfo info) {
		if (!Fixtures.isDead(level, pos, state)) {
			return;
		}
		if (state.getValue(PoweredRailBlock.POWERED)) {
			level.setBlock(pos, state.setValue(PoweredRailBlock.POWERED, false), Block.UPDATE_ALL);
			level.updateNeighborsAt(pos.below(), state.getBlock());
			level.updateNeighborsAt(pos.above(), state.getBlock());
		}
		info.cancel();
	}
}
