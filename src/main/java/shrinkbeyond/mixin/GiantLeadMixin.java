package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.giant.GiantSize;

/** A lead in a giant's hand is as much longer as they are bigger, and tugs as hard as they walk fast. */
@Mixin(Leashable.class)
interface GiantLeadMixin {
	/** How far off it starts to pull, and how far off it breaks. */
	@Redirect(method = "tickLeash", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Leashable;leashSnapDistance()D"))
	private static double shrinkbeyond$breaksFurtherOff(Leashable leashed) {
		return leashed.leashSnapDistance() * GiantSize.scaleOf(leashed.getLeashHolder());
	}

	@Redirect(
		method = {"tickLeash", "computeElasticInteraction"},
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Leashable;leashElasticDistance()D")
	)
	private static double shrinkbeyond$longerLead(Leashable leashed) {
		return leashed.leashElasticDistance() * GiantSize.scaleOf(leashed.getLeashHolder());
	}

	@Redirect(method = "canHaveALeashAttachedTo", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Leashable;leashSnapDistance()D"))
	private double shrinkbeyond$tiedFromFurtherOff(Leashable leashed, Entity holder) {
		return leashed.leashSnapDistance() * GiantSize.scaleOf(holder);
	}
}
