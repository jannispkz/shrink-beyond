package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.circuit.Circuits;

/** In the hidden world redstone only sets a crafter off. The one in the real world has what is in it. */
@Mixin(CrafterBlock.class)
abstract class LittleCrafterMixin {
	@Inject(method = "dispenseFrom", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$craftThere(BlockState state, ServerLevel level, BlockPos pos, CallbackInfo info) {
		if (Circuits.isHidden(level)) {
			Circuits.fire(pos);
			info.cancel();
		}
	}
}
