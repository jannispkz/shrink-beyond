package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.interact.Machines;

/** Droppers go off through here as well. */
@Mixin(DispenserBlock.class)
abstract class MachinesDispenserMixin {
	/** After the normal job, so that nothing it shoots starts on top of someone. */
	@Inject(method = "tick", at = @At("TAIL"))
	private void shrinkbeyond$shootOut(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo info) {
		Machines.shootOut(level, pos, state);
	}
}
