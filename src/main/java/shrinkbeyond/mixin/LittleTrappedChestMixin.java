package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.circuit.Circuits;

/** A trapped chest in the hidden world gives power for who has the one out in the real world open. */
@Mixin(ChestBlockEntity.class)
abstract class LittleTrappedChestMixin {
	@Inject(method = "getOpenCount", at = @At("HEAD"), cancellable = true)
	private static void shrinkbeyond$countTheRealOne(BlockGetter level, BlockPos pos, CallbackInfoReturnable<Integer> info) {
		if (Circuits.isHidden(level)) {
			info.setReturnValue(Circuits.viewers(pos));
		}
	}
}
