package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.giant.Pace;
import shrinkbeyond.interact.Climbing;
import shrinkbeyond.size.TinyMovement;
import shrinkbeyond.size.TinySize;

/** Shrinks the fixed speeds in the movement code that no attribute controls. */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	@Unique
	private double shrinkbeyond$scale() {
		return TinySize.scaleOf((Entity) (Object) this);
	}

	/** Dropped things leave just under the eyes, which for someone tiny is much less than for someone big. */
	@ModifyConstant(method = "createItemStackToDrop", constant = @Constant(doubleValue = 0.3F))
	private double shrinkbeyond$dropFromTheHand(double below) {
		return below * this.shrinkbeyond$scale();
	}

	/** Levitation lifts as much as it does for someone big. A giant rises as fast as they do everything else. */
	@ModifyConstant(method = "travelInAir", constant = @Constant(doubleValue = 0.05))
	private double shrinkbeyond$floatByHeight(double speed) {
		return speed * this.shrinkbeyond$scale() * GiantSize.pace((Entity) (Object) this);
	}

	/** And slow falling slows as much. */
	@ModifyConstant(method = "getEffectiveGravity", constant = @Constant(doubleValue = 0.01))
	private double shrinkbeyond$fallSlowlyByHeight(double speed) {
		return speed * this.shrinkbeyond$scale();
	}

	/** The game stops anything slower than this, which would be normal walking speed for a tiny player. */
	@ModifyConstant(method = "aiStep", constant = @Constant(doubleValue = 0.003))
	private double shrinkbeyond$allowSlowMovement(double slowest) {
		return slowest * this.shrinkbeyond$scale();
	}

	/** The same limit for players, where it is squared. */
	@ModifyConstant(method = "aiStep", constant = @Constant(doubleValue = 9.0E-6))
	private double shrinkbeyond$allowSlowWalking(double slowest) {
		return slowest * Math.pow(this.shrinkbeyond$scale(), 2);
	}

	/** Sinking in water, and the slow speed at which it stops. */
	@ModifyConstant(method = "getFluidFallingAdjustedMovement", constant = {@Constant(doubleValue = 0.003), @Constant(doubleValue = -0.003), @Constant(doubleValue = 0.005)})
	private double shrinkbeyond$sinkSlower(double speed) {
		return speed * this.shrinkbeyond$scale();
	}

	/** How high an edge can be to hop onto it out of the water. The water of a full block is two pixels below its edge. */
	@ModifyConstant(method = "jumpOutOfFluid", constant = @Constant(doubleValue = 0.6F))
	private double shrinkbeyond$climbOutOfWater(double height) {
		return this.shrinkbeyond$scale() < 1.0 ? height * 0.25 : height;
	}

	@ModifyConstant(method = "jumpOutOfFluid", constant = @Constant(doubleValue = 0.3F))
	private double shrinkbeyond$hopOutOfWater(double speed) {
		double scale = this.shrinkbeyond$scale();
		return scale < 1.0 ? speed * Math.max(scale * 2.0, 0.045) : speed;
	}

	@ModifyArg(
		method = "jumpFromGround",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;addDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V")
	)
	private Vec3 shrinkbeyond$fitSprintJump(Vec3 push) {
		return push.scale(TinyMovement.speed((Entity) (Object) this) * GiantSize.pace((Entity) (Object) this));
	}

	@Inject(method = "getJumpBoostPower", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$shrinkJumpBoost(CallbackInfoReturnable<Float> info) {
		info.setReturnValue((float) (info.getReturnValue() * this.shrinkbeyond$scale()));
	}

	@ModifyConstant(method = "handleRelativeFrictionAndCalculateMovement", constant = @Constant(doubleValue = 0.2))
	private double shrinkbeyond$climbSlower(double speed) {
		LivingEntity entity = (LivingEntity) (Object) this;
		double pace = GiantSize.pace(entity);
		if (pace > 1.0) {
			// Gravity takes its share of this speed, and what is left is what grows with them.
			return entity.getGravity() + (speed - entity.getGravity()) * pace;
		}
		double scale = this.shrinkbeyond$scale();
		return speed * scale * (scale < 1.0 && Climbing.isAtString(entity) ? 2.0 : 1.0);
	}

	@ModifyConstant(method = "handleOnClimbable", constant = {@Constant(doubleValue = 0.15F), @Constant(doubleValue = -0.15F)})
	private double shrinkbeyond$holdOnToLadder(double speed) {
		return speed * this.shrinkbeyond$scale() * GiantSize.pace((Entity) (Object) this);
	}

	/** Crumbs of food fall from the mouth, which is a lot closer to the eyes of a tiny player. */
	@Redirect(method = "spawnItemParticles", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;add(DDD)Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 shrinkbeyond$eatCloser(Vec3 offset, double x, double y, double z) {
		return offset.scale(this.shrinkbeyond$scale()).add(x, y, z);
	}

	@ModifyVariable(method = "updateWalkAnimation", at = @At("HEAD"), argsOnly = true)
	private float shrinkbeyond$swingLegs(float distance) {
		LivingEntity entity = (LivingEntity) (Object) this;
		double legs = Math.sqrt(GiantSize.scaleOf(entity));
		// The long legs of a giant swing just as far, only slower.
		((Pace) entity.walkAnimation).shrinkbeyond$setPace((float) (1.0 / legs));
		return (float) (distance / (TinyMovement.stride(entity) * legs));
	}
}
