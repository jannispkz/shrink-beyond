package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.circuit.Circuits;

@Mixin(BasePressurePlateBlock.class)
abstract class CircuitPlateMixin {
	@Inject(method = "getEntityCount", at = @At("HEAD"), cancellable = true)
	private static void shrinkbeyond$whoIsReallyThere(Level level, AABB box, Class<? extends Entity> kind, CallbackInfoReturnable<Integer> info) {
		if (Circuits.isHidden(level)) {
			info.setReturnValue(Circuits.countOn(box, kind));
		}
	}
}
