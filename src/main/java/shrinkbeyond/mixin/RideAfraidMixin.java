package shrinkbeyond.mixin;

import javax.annotation.Nullable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.wild.Rides;

@Mixin(AvoidEntityGoal.class)
abstract class RideAfraidMixin {
	@Shadow
	@Final
	protected PathfinderMob mob;

	@Shadow
	@Nullable
	protected LivingEntity toAvoid;

	/** A rabbit does not run from its friends. */
	@Inject(method = "canUse", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$stayWithFriends(CallbackInfoReturnable<Boolean> info) {
		if (info.getReturnValueZ() && this.toAvoid instanceof Player player && Rides.isFriend(this.mob, player)) {
			info.setReturnValue(false);
		}
	}
}
