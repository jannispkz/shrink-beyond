package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import shrinkbeyond.giant.GiantSize;

/** A lead in a giant's hand is as much longer as they are bigger, and tugs as hard as they walk fast. */
@Mixin(Leashable.class)
interface GiantLeadMixin {
	/** How far off it starts to pull, and how far off it breaks. */
	@ModifyConstant(method = "tickLeash", constant = {@Constant(doubleValue = 6.0), @Constant(doubleValue = 10.0)})
	private static double shrinkbeyond$longerLead(double length, Entity leashed) {
		return length * GiantSize.scaleOf(((Leashable) leashed).getLeashHolder());
	}

	/** Or whoever is on it would be left behind until it broke after all. */
	@ModifyConstant(method = "legacyElasticRangeLeashBehaviour", constant = @Constant(doubleValue = 0.4))
	private static double shrinkbeyond$tugAlong(double pull, Entity leashed, Entity holder) {
		return pull * GiantSize.pace(holder);
	}
}
