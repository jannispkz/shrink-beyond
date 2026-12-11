package shrinkbeyond.mixin;

import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.sensing.TemptingSensor;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.size.TinySize;

/** The two ways animals follow food: the old kind with goals, and the newer kind with brains. */
@Mixin({TemptGoal.class, TemptingSensor.class})
abstract class TinyBodyTemptMixin {
	@Redirect(method = "<clinit>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/targeting/TargetingConditions;forNonCombat()Lnet/minecraft/world/entity/ai/targeting/TargetingConditions;"))
	private static TargetingConditions shrinkbeyond$lookForFood() {
		TargetingConditions look = TargetingConditions.forNonCombat();
		((TinySize.FoodLook) look).shrinkbeyond$lookForFood();
		return look;
	}
}
