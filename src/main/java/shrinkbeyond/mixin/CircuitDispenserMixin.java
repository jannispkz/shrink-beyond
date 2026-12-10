package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DropperBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.circuit.Circuits;

/** In the hidden world redstone only sets them off. What is in them comes out of the one in the real world. */
@Mixin({DispenserBlock.class, DropperBlock.class})
abstract class CircuitDispenserMixin {
	@Inject(method = "dispenseFrom", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$comeOutThere(ServerLevel level, BlockState state, BlockPos pos, CallbackInfo info) {
		if (Circuits.isHidden(level)) {
			Circuits.fire(pos);
			info.cancel();
		}
	}
}
