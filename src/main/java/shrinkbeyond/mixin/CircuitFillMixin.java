package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.circuit.Circuits;

/** A comparator in the hidden world reads how full the container out in the real world is. */
@Mixin({DispenserBlock.class, HopperBlock.class, ChestBlock.class, BarrelBlock.class, ShulkerBoxBlock.class, JukeboxBlock.class, CrafterBlock.class})
abstract class CircuitFillMixin {
	@Inject(method = "getAnalogOutputSignal", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$readTheRealOne(BlockState state, Level level, BlockPos pos, Direction side, CallbackInfoReturnable<Integer> info) {
		if (Circuits.isHidden(level)) {
			info.setReturnValue(Circuits.fill(pos));
		}
	}
}
