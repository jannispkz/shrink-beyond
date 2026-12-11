package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.LavaFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.circuit.Circuits;

@Mixin(LavaFluid.class)
abstract class CircuitLavaMixin {
	/** Little lava falling into big water turns to stone where it is, as the big water cannot be changed by a drop. */
	@Inject(method = "spreadTo", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$ontoBigWater(LevelAccessor level, BlockPos pos, BlockState state, Direction direction, FluidState fluid, CallbackInfo info) {
		if (direction == Direction.DOWN && level instanceof ServerLevel server && Circuits.isHidden(server)
			&& level.getFluidState(pos).is(FluidTags.WATER) && Circuits.isFixed(server, pos)) {
			if (!Circuits.isFixed(server, pos.above())) {
				level.setBlock(pos.above(), Blocks.STONE.defaultBlockState(), 3);
			}
			info.cancel();
		}
	}
}
