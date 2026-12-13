package shrinkbeyond.mixin;

import javax.annotation.Nullable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.wild.Hiding;

/** Someone tiny is soon lost again: not far away any more, or out of sight for a moment. */
@Mixin(TargetGoal.class)
abstract class HidingChaseMixin {
	@Shadow
	@Final
	protected Mob mob;

	@Shadow
	@Nullable
	protected LivingEntity targetMob;

	@Shadow
	protected int unseenMemoryTicks;

	@Shadow
	protected abstract double getFollowDistance();

	@Redirect(method = "canContinueToUse", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/goal/target/TargetGoal;getFollowDistance()D"))
	private double shrinkbeyond$loseTinyOnes(TargetGoal goal) {
		LivingEntity target = this.shrinkbeyond$target();
		return target != null && Hiding.isHardToFollow(this.mob, target) ? this.getFollowDistance() * Hiding.CHASE : this.getFollowDistance();
	}

	@Redirect(
		method = "canContinueToUse",
		at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/ai/goal/target/TargetGoal;unseenMemoryTicks:I", opcode = Opcodes.GETFIELD)
	)
	private int shrinkbeyond$forgetTinyOnes(TargetGoal goal) {
		LivingEntity target = this.shrinkbeyond$target();
		return target != null && TinySize.isTiny(target) ? Math.min(Hiding.SEARCH_TICKS, this.unseenMemoryTicks) : this.unseenMemoryTicks;
	}

	@Unique
	@Nullable
	private LivingEntity shrinkbeyond$target() {
		return this.mob.getTarget() == null ? this.targetMob : this.mob.getTarget();
	}
}
