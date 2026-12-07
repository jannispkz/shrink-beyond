package tinymod.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import tinymod.size.TinyClipContext;
import tinymod.size.TinyMovement;
import tinymod.size.TinySize;

@Mixin(Entity.class)
abstract class EntityMixin {
	/** Walking, swimming, flying and steering in the air all add their speed here. */
	@ModifyVariable(method = "moveRelative", at = @At("HEAD"), argsOnly = true)
	private float tinymod$moveSlower(float speed) {
		return (float) (speed * TinyMovement.speed((Entity) (Object) this));
	}

	/** The game ignores movement shorter than this, which would be a whole step for someone small enough. */
	@ModifyConstant(method = "move", constant = @Constant(doubleValue = 1.0E-7, ordinal = 1))
	private double tinymod$allowSmallSteps(double shortest) {
		return shortest * Math.pow(TinySize.scaleOf((Entity) (Object) this), 2);
	}

	/** Footsteps and the bobbing view follow the distance walked. */
	@ModifyConstant(method = "move", constant = @Constant(floatValue = 0.6F))
	private float tinymod$takeSmallerSteps(float stepLength) {
		return (float) (stepLength / TinyMovement.stride((Entity) (Object) this));
	}

	/** Flowing water would sweep tiny players away before they can swim anywhere. */
	@ModifyArg(
		method = "updateFluidHeightAndDoFluidPushing(Ljava/util/function/Predicate;)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;add(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;", ordinal = 1)
	)
	private Vec3 tinymod$pushLess(Vec3 push) {
		return push.scale(TinySize.scaleOf((Entity) (Object) this));
	}

	@ModifyConstant(method = "spawnSprintParticle", constant = @Constant(doubleValue = 0.1))
	private double tinymod$kickUpDustAtTheFeet(double height) {
		return height * TinySize.scaleOf((Entity) (Object) this);
	}

	@Redirect(method = "pick", at = @At(value = "NEW", target = "net/minecraft/world/level/ClipContext"))
	private ClipContext tinymod$lookThroughPlants(Vec3 from, Vec3 to, ClipContext.Block block, ClipContext.Fluid fluid, Entity entity) {
		return TinySize.isTiny(entity) ? new TinyClipContext(from, to, block, fluid, entity) : new ClipContext(from, to, block, fluid, entity);
	}
}
