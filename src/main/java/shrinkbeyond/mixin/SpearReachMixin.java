package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.AttackRange;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.play.Spears;

/** How far a spear reaches, and how close is too close for it, goes with the size of who holds it. */
@Mixin(AttackRange.class)
abstract class SpearReachMixin {
	@Inject(method = {"effectiveMinRange", "effectiveMaxRange"}, at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$asLongAsTheirArms(Entity holder, CallbackInfoReturnable<Float> info) {
		info.setReturnValue((float) (info.getReturnValue() * Spears.length(holder)));
	}

	/** Without a spear this is the reach of their arms, which has their size in it already. */
	@ModifyVariable(method = "defaultFor", at = @At("STORE"))
	private static float shrinkbeyond$notTwice(float reach, LivingEntity holder) {
		return (float) (reach / Spears.length(holder));
	}
}
