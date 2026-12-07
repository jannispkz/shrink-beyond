package tinymod.mixin;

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
import tinymod.size.TinyMovement;
import tinymod.size.TinySize;

/** Shrinks the fixed speeds in the movement code that no attribute controls. */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	@Unique
	private double tinymod$scale() {
		return TinySize.scaleOf((Entity) (Object) this);
	}

	/** The game stops anything slower than this, which would be normal walking speed for a tiny player. */
	@ModifyConstant(method = "aiStep", constant = @Constant(doubleValue = 0.003))
	private double tinymod$allowSlowMovement(double slowest) {
		return slowest * this.tinymod$scale();
	}

	/** Sinking in water, and the slow speed at which it stops. */
	@ModifyConstant(method = "getFluidFallingAdjustedMovement", constant = {@Constant(doubleValue = 0.003), @Constant(doubleValue = -0.003), @Constant(doubleValue = 0.005)})
	private double tinymod$sinkSlower(double speed) {
		return speed * this.tinymod$scale();
	}

	/** How high an edge can be to hop onto it out of the water. The water of a full block is two pixels below its edge. */
	@ModifyConstant(method = "travel", constant = @Constant(doubleValue = 0.6F))
	private double tinymod$climbOutOfWater(double height) {
		return TinySize.isTiny((Entity) (Object) this) ? height * 0.25 : height;
	}

	@ModifyConstant(method = "travel", constant = @Constant(doubleValue = 0.3F))
	private double tinymod$hopOutOfWater(double speed) {
		return TinySize.isTiny((Entity) (Object) this) ? speed * Math.max(this.tinymod$scale() * 2.0, 0.045) : speed;
	}

	@ModifyArg(
		method = "jumpFromGround",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;addDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V")
	)
	private Vec3 tinymod$shortenSprintJump(Vec3 push) {
		return push.scale(TinyMovement.speed((Entity) (Object) this));
	}

	@Inject(method = "getJumpBoostPower", at = @At("RETURN"), cancellable = true)
	private void tinymod$shrinkJumpBoost(CallbackInfoReturnable<Float> info) {
		info.setReturnValue((float) (info.getReturnValue() * this.tinymod$scale()));
	}

	@ModifyConstant(method = "handleRelativeFrictionAndCalculateMovement", constant = @Constant(doubleValue = 0.2))
	private double tinymod$climbSlower(double speed) {
		double scale = this.tinymod$scale();
		return speed * scale * (2.0 - scale);
	}

	@ModifyConstant(method = "handleOnClimbable", constant = {@Constant(doubleValue = 0.15F), @Constant(doubleValue = -0.15F)})
	private double tinymod$holdOnToLadder(double speed) {
		return speed * this.tinymod$scale();
	}

	/** Crumbs of food fall from the mouth, which is a lot closer to the eyes of a tiny player. */
	@Redirect(method = "spawnItemParticles", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;add(DDD)Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 tinymod$eatCloser(Vec3 offset, double x, double y, double z) {
		return offset.scale(this.tinymod$scale()).add(x, y, z);
	}

	@ModifyVariable(method = "updateWalkAnimation", at = @At("HEAD"), argsOnly = true)
	private float tinymod$swingLegs(float distance) {
		return (float) (distance / TinyMovement.stride((Entity) (Object) this));
	}
}
