package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.size.TinySize;

/** Tiny players are noticed late, but the food in their hand smells as good as anyone's. */
@Mixin(TargetingConditions.class)
abstract class TinyBodyTargetingMixin implements TinySize.FoodLook {
	@Unique
	private boolean shrinkbeyond$forFood;

	@Override
	public void shrinkbeyond$lookForFood() {
		this.shrinkbeyond$forFood = true;
	}

	/** Each animal that follows food looks with a copy of its own. */
	@Inject(method = "copy", at = @At("RETURN"))
	private void shrinkbeyond$copyLookingForFood(CallbackInfoReturnable<TargetingConditions> info) {
		if (this.shrinkbeyond$forFood) {
			((TinySize.FoodLook) info.getReturnValue()).shrinkbeyond$lookForFood();
		}
	}

	@Redirect(method = "test", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getVisibilityPercent(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;)D"))
	private double shrinkbeyond$seeFoodFromAfar(LivingEntity target, ServerLevel level, Entity looker) {
		double seen = target.getVisibilityPercent(level, looker);
		return this.shrinkbeyond$forFood && TinySize.isTiny(target) ? seen / TinySize.NOTICED : seen;
	}
}
