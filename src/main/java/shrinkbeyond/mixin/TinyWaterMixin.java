package shrinkbeyond.mixin;

import it.unimi.dsi.fastutil.objects.Reference2ObjectMap;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fluids.FluidType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.little.LittleBoat;
import shrinkbeyond.pixel.TinyWater;
import shrinkbeyond.size.TinySize;

/**
 * Tiny players and tiny things are in water when they are in drops of it, so they swim, float and run out of breath.
 * In drops of lava they are in lava, and burn.
 */
@Mixin(EntityFluidInteraction.class)
abstract class TinyWaterMixin {
	@Shadow
	@Final
	private List<Object> fluidTrackers;

	@Shadow
	@Final
	private Reference2ObjectMap<FluidType, Object> fluidTrackersByType;

	@Shadow
	private FluidType eyeFluid;

	@Shadow
	public abstract void visitedFluidDuringMovement(Fluid fluid);

	@Inject(method = "update", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$standInDrops(Entity entity, boolean ignoreCurrent, CallbackInfoReturnable<Boolean> info) {
		if (!TinySize.fitsInTinyPlaces(entity) || entity.getFluidInteractionBox() == null) {
			return;
		}
		AABB box = entity.getBoundingBox().deflate(0.001 * TinySize.TINY_SCALE);
		boolean wet = this.shrinkbeyond$standIn(entity, box, Fluids.WATER, Blocks.WATER);
		// Players are taken along where they move, in PlayerMixin.
		if (wet && !ignoreCurrent && !(entity instanceof Player)) {
			entity.setDeltaMovement(entity.getDeltaMovement().add(TinyWater.current(entity.level(), box).scale(0.014 * TinySize.TINY_SCALE)));
		}
		if (wet | this.shrinkbeyond$standIn(entity, box, Fluids.LAVA, Blocks.LAVA)) {
			info.setReturnValue(true);
		}
	}

	/** Whether they are in drops of this. */
	@Unique
	private boolean shrinkbeyond$standIn(Entity entity, AABB box, Fluid fluid, Block block) {
		double depth = TinyWater.depth(entity.level(), box, block);
		boolean headUnder = TinyWater.covers(entity.level(), entity.getEyePosition(), block);
		if (depth < 0.0 && !headUnder) {
			return false;
		}
		// The game makes a note of every fluid someone is in, and this has it make one.
		this.visitedFluidDuringMovement(fluid);
		for (Object note : this.fluidTrackers) {
			FluidTrackerAccessor tracker = (FluidTrackerAccessor) note;
			if (tracker.shrinkbeyond$fluid().value() == fluid) {
				tracker.shrinkbeyond$setHeight(Math.max(tracker.shrinkbeyond$height(), depth));
				if (tracker.shrinkbeyond$pos() == null) {
					tracker.shrinkbeyond$setPos(entity.blockPosition());
				}
				if (headUnder) {
					tracker.shrinkbeyond$setEyesInside(true);
					this.eyeFluid = fluid.getFluidType();
				}
				this.fluidTrackersByType.put(fluid.getFluidType(), note);
			}
		}
		return depth >= 0.0;
	}

	/** Flowing water would sweep tiny players away before they can swim anywhere. */
	@Redirect(method = "applyCurrentsTo", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;addDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
	private void shrinkbeyond$pushLess(Entity entity, Vec3 push) {
		entity.addDeltaMovement(push.scale(entity instanceof LittleBoat ? TinySize.TINY_SCALE : TinySize.scaleOf(entity)));
	}
}
