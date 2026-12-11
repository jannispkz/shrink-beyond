package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.Boat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import shrinkbeyond.giant.GiantSize;

/** A boat pulls itself along by how far past the slack of its lead it is. */
@Mixin(Boat.class)
abstract class GiantLeadBoatMixin {
	@ModifyConstant(method = "elasticRangeLeashBehaviour", constant = @Constant(doubleValue = 6.0))
	private double shrinkbeyond$slack(double length, Entity holder) {
		return length * GiantSize.scaleOf(holder);
	}
}
