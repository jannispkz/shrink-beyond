package shrinkbeyond.mixin;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.circuit.Circuits;

/** A bell that is rung in the hidden world swings out in the real one. */
@Mixin(BellBlockEntity.class)
abstract class LittleBellMixin {
	@Inject(method = "onHit", at = @At("HEAD"))
	private void shrinkbeyond$swingTheRealOne(Direction side, CallbackInfo info) {
		BlockEntity bell = (BlockEntity) (Object) this;
		if (Circuits.isHidden(bell.getLevel())) {
			Circuits.rang(bell.getBlockPos(), side);
		}
	}
}
