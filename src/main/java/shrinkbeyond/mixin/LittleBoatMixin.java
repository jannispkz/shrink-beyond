package shrinkbeyond.mixin;

import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.little.LittleBoat;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** What the big boat keeps to itself about water, speed and size. */
@Mixin(AbstractBoat.class)
abstract class LittleBoatMixin {
	@Shadow
	private double waterLevel;

	@Inject(method = "checkInWater", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$floatOnDrops(CallbackInfoReturnable<Boolean> info) {
		if ((Object) this instanceof LittleBoat boat) {
			double surface = boat.pouredSurface();
			if (surface > this.waterLevel) {
				this.waterLevel = surface;
				info.setReturnValue(true);
			}
		}
	}

	@Inject(method = "isUnderwater", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$sinkInDrops(CallbackInfoReturnable<AbstractBoat.Status> info) {
		if (info.getReturnValue() == null && (Object) this instanceof LittleBoat boat && boat.isUnderPoured()) {
			info.setReturnValue(AbstractBoat.Status.UNDER_WATER);
		}
	}

	/** How far above the water it comes up after falling in. */
	@ModifyConstant(method = "floatBoat", constant = @Constant(doubleValue = 0.101))
	private double shrinkbeyond$surfaceBySize(double above) {
		return (Object) this instanceof LittleBoat ? above * TinySize.TINY_SCALE : above;
	}

	@ModifyConstant(method = "controlBoat", constant = {@Constant(floatValue = 0.005F), @Constant(floatValue = 0.04F)})
	private float shrinkbeyond$rowBySize(float strength) {
		return (Object) this instanceof LittleBoat ? (float) (strength * TinySize.TINY_SCALE) : strength;
	}

	@Inject(method = "getPickResult", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$pickALittleOne(CallbackInfoReturnable<ItemStack> info) {
		if ((Object) this instanceof LittleBoat) {
			info.setReturnValue(TinyItem.shrink(info.getReturnValue()));
		}
	}

	/** Who it bumps into, or takes aboard. */
	@Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;inflate(DDD)Lnet/minecraft/world/phys/AABB;"))
	private AABB shrinkbeyond$reachBySize(AABB box, double x, double y, double z) {
		double scale = (Object) this instanceof LittleBoat ? TinySize.TINY_SCALE : 1.0;
		return box.inflate(x * scale, y * scale, z * scale);
	}
}
