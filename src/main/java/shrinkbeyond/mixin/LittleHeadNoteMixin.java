package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.play.LittleKeepsakes;

/** A little mob head on a little note block gives it the mob's voice. In the hidden world the head is not there. */
@Mixin(NoteBlock.class)
abstract class LittleHeadNoteMixin {
	@Inject(method = "setInstrument", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$littleHead(LevelAccessor level, BlockPos pos, BlockState state, CallbackInfoReturnable<BlockState> info) {
		if (Circuits.isHidden(level)) {
			NoteBlockInstrument head = LittleKeepsakes.headAt(pos.above());
			if (head != null) {
				info.setReturnValue(state.setValue(NoteBlock.INSTRUMENT, head));
			}
		}
	}
}
