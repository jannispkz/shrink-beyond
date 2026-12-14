package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.interact.Solids;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.little.LittleBoat;
import shrinkbeyond.little.LittleCart;
import shrinkbeyond.little.LittleCushion;
import shrinkbeyond.little.LittlePainting;
import shrinkbeyond.pixel.LittleChoking;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinyClipContext;
import shrinkbeyond.size.TinyMovement;
import shrinkbeyond.size.TinySize;

@Mixin(Entity.class)
abstract class EntityMixin {
	/** Walking, swimming, flying and steering in the air all add their speed here. */
	@ModifyVariable(method = "moveRelative", at = @At("HEAD"), argsOnly = true)
	private float shrinkbeyond$moveSlower(float speed) {
		return (float) (speed * TinyMovement.speed((Entity) (Object) this));
	}

	@Inject(method = "baseTick", at = @At("HEAD"))
	private void shrinkbeyond$standOnTopOfSoftGround(CallbackInfo info) {
		Solids.rise((Entity) (Object) this);
	}

	/** Cows, friends and arrows push with the force for someone big, which would send a tiny player across the room. */
	@Redirect(method = "push(DDD)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;addDeltaMovement(DDD)V"))
	private void shrinkbeyond$pushGently(Entity pushed, double x, double y, double z) {
		double scale = TinySize.scaleOf(pushed);
		pushed.addDeltaMovement(x * scale, y * scale, z * scale);
	}

	/** Tiny things are seen from as far as the normal ones, though no further than a tiny friend. */
	@Inject(method = "shouldRenderAtSqrDistance", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$seeTinyThings(double distance, CallbackInfoReturnable<Boolean> info) {
		Entity self = (Entity) (Object) this;
		if (!info.getReturnValueZ() && (TinySize.fitsInTinyPlaces(self) || self instanceof LittleBoat || self instanceof LittleCart
			|| self instanceof LittlePainting || self instanceof LittleCushion)) {
			info.setReturnValue(TinySize.isInSight(self, distance));
		}
	}

	/** A column of bubbles a block wide does nothing to legs that big, just as rivers do not carry them off. */
	@Inject(method = "handleOnInsideBubbleColumn", at = @At("HEAD"), cancellable = true)
	private static void shrinkbeyond$standInTheBubbles(Entity entity, boolean down, CallbackInfo info) {
		if (GiantSize.isGiant(entity)) {
			info.cancel();
		}
	}

	@Inject(method = "handleOnAboveBubbleColumn", at = @At("HEAD"), cancellable = true)
	private static void shrinkbeyond$standOverTheBubbles(Entity entity, boolean down, BlockPos pos, CallbackInfo info) {
		if (GiantSize.isGiant(entity)) {
			info.cancel();
		}
	}

	@ModifyConstant(method = "handleOnInsideBubbleColumn", constant = {@Constant(doubleValue = -0.3), @Constant(doubleValue = 0.03), @Constant(doubleValue = 0.7), @Constant(doubleValue = 0.06)})
	private static double shrinkbeyond$bubbleGently(double speed, Entity entity) {
		return speed * TinySize.scaleOf(entity);
	}

	@ModifyConstant(method = "handleOnAboveBubbleColumn", constant = {@Constant(doubleValue = -0.9), @Constant(doubleValue = 0.03), @Constant(doubleValue = 1.8), @Constant(doubleValue = 0.1)})
	private static double shrinkbeyond$bubbleUpGently(double speed, Entity entity) {
		return speed * TinySize.scaleOf(entity);
	}

	/** The game ignores movement shorter than this, which would be a whole step for someone small enough. */
	@ModifyConstant(method = "move", constant = @Constant(doubleValue = 1.0E-7, ordinal = 1))
	private double shrinkbeyond$allowSmallSteps(double shortest) {
		return shortest * Math.pow(TinySize.scaleOf((Entity) (Object) this), 2);
	}

	/** Footsteps and the bobbing view follow the distance walked, counted in steps of the player's own size. */
	@ModifyConstant(method = "applyMovementEmissionAndPlaySound", constant = @Constant(doubleValue = 0.6F))
	private double shrinkbeyond$takeSmallerSteps(double stepLength) {
		Entity entity = (Entity) (Object) this;
		return stepLength / (TinyMovement.stride(entity) * GiantSize.scaleOf(entity));
	}

	/**
	 * The game looks a few pixels below the feet for the block that is walked on. Under a tiny player that reaches
	 * through the floor of a grate or the top of a little block, and footsteps would sound like the grass underneath.
	 */
	@Inject(method = "getOnPos(F)Lnet/minecraft/core/BlockPos;", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$standOnWhatHolds(float below, CallbackInfoReturnable<BlockPos> info) {
		Entity self = (Entity) (Object) this;
		if (TinySize.isTiny(self) && self.mainSupportingBlockPos.isPresent()) {
			info.setReturnValue(self.mainSupportingBlockPos.get());
		}
	}


	@ModifyConstant(method = "spawnSprintParticle", constant = @Constant(doubleValue = 0.1))
	private double shrinkbeyond$kickUpDustAtTheFeet(double height) {
		return height * TinySize.scaleOf((Entity) (Object) this);
	}

	/** The dust flies back as fast as the runner is for their size, or it would only go up, into their own face. */
	@ModifyConstant(method = "spawnSprintParticle", constant = @Constant(doubleValue = -4.0))
	private double shrinkbeyond$kickDustBack(double back) {
		return back / TinySize.scaleOf((Entity) (Object) this);
	}

	/** The game finds the ground from higher up than a tiny jump goes, and would leave dust hanging in the air. */
	@Inject(method = "canSpawnSprintParticle", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$noDustInTheAir(CallbackInfoReturnable<Boolean> info) {
		Entity self = (Entity) (Object) this;
		if (TinySize.isTiny(self) && !self.onGround()) {
			info.setReturnValue(false);
		}
	}

	/**
	 * The game's own check, but with the tiny shape of blocks that have one. A tiny player chokes only where a block
	 * would choke anyone and there really is something around their head, also at the edge of an opening.
	 */
	@Inject(method = "isInWall", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$breatheInside(CallbackInfoReturnable<Boolean> info) {
		Entity self = (Entity) (Object) this;
		if (!TinySize.isTiny(self) && !TinyAnimals.is(self) || self.noPhysics) {
			return;
		}
		float width = self.getBbWidth() * 0.8F;
		AABB head = AABB.ofSize(self.getEyePosition(), width, 1.0E-6, width);
		info.setReturnValue(BlockPos.betweenClosedStream(head).anyMatch(pos -> {
			BlockState state = self.level().getBlockState(pos);
			// A block of pixels does not choke as a whole, but what is in it can.
			if (state.getBlock() instanceof PixelBlock) {
				return LittleChoking.chokes(self.level(), pos, head);
			}
			if (state.isAir() || !state.isSuffocating(self.level(), pos)) {
				return false;
			}
			VoxelShape tiny = TinyShapes.of(state, self.level(), pos);
			VoxelShape shape = tiny != null ? tiny : state.getCollisionShape(self.level(), pos);
			return Shapes.joinIsNotEmpty(shape.move(pos.getX(), pos.getY(), pos.getZ()), Shapes.create(head), BooleanOp.AND);
		}));
	}

	@Redirect(method = "pick", at = @At(value = "NEW", target = "net/minecraft/world/level/ClipContext"))
	private ClipContext shrinkbeyond$lookThroughPlants(Vec3 from, Vec3 to, ClipContext.Block block, ClipContext.Fluid fluid, Entity entity) {
		return TinySize.isTiny(entity) ? new TinyClipContext(from, to, block, fluid, entity) : new ClipContext(from, to, block, fluid, entity);
	}
}
