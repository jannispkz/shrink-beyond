package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.Orientation;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.circuit.Circuits;

/** Everywhere lava asks how long it waits before it flows on. */
@Mixin(LiquidBlock.class)
abstract class CircuitLiquidMixin {
	@Inject(method = "onPlace", at = @At("HEAD"))
	private void shrinkbeyond$feelHeat(BlockState state, Level level, BlockPos pos, BlockState before, boolean moved, CallbackInfo info) {
		Circuits.feelHeat(level, pos);
	}

	@Inject(method = "neighborChanged", at = @At("HEAD"))
	private void shrinkbeyond$feelHeat(BlockState state, Level level, BlockPos pos, Block block, @Nullable Orientation from, boolean moved, CallbackInfo info) {
		Circuits.feelHeat(level, pos);
	}

	@Inject(method = "updateShape", at = @At("HEAD"))
	private void shrinkbeyond$feelHeat(
		BlockState state, LevelReader reader, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos from, BlockState next, RandomSource random,
		CallbackInfoReturnable<BlockState> info
	) {
		if (reader instanceof LevelAccessor level) {
			Circuits.feelHeat(level, pos);
		}
	}
}
