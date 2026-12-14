package shrinkbeyond.mixin;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DetectorRailBlock;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.circuit.Circuits;

/** A little detector rail is in the hidden world, and the carts on it are not. */
@Mixin(DetectorRailBlock.class)
abstract class CircuitDetectorMixin {
	@Inject(method = "getInteractingMinecartOfType", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$noticeLittleCarts(
		Level level, BlockPos pos, Class<? extends AbstractMinecart> type, Predicate<Entity> filter, CallbackInfoReturnable<List<?>> info
	) {
		if (Circuits.isHidden(level)) {
			AABB rail = new AABB(pos.getX() + 0.2, pos.getY(), pos.getZ() + 0.2, pos.getX() + 0.8, pos.getY() + 0.8, pos.getZ() + 0.8);
			info.setReturnValue(Circuits.cartsOn(rail, type));
		}
	}
}
