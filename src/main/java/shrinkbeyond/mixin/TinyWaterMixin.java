package shrinkbeyond.mixin;

import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.fluids.FluidType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.pixel.TinyWater;
import shrinkbeyond.size.TinySize;

/** Tiny players and tiny things are in water when they are in drops of it, so they swim, float and run out of breath. */
@Mixin(Entity.class)
abstract class TinyWaterMixin {
	@Shadow
	private FluidType forgeFluidTypeOnEyes;

	@Shadow
	protected abstract void setFluidTypeHeight(FluidType type, double height);

	@Inject(method = "updateFluidHeightAndDoFluidPushing(Ljava/util/function/Predicate;)V", at = @At("RETURN"))
	private void shrinkbeyond$standInDrops(Predicate<FluidState> counts, CallbackInfo info) {
		Entity self = (Entity) (Object) this;
		if (!TinySize.fitsInTinyPlaces(self) || !counts.test(Fluids.WATER.defaultFluidState())) {
			return;
		}
		AABB box = self.getBoundingBox().deflate(0.001 * TinySize.TINY_SCALE);
		double depth = TinyWater.depth(self.level(), box);
		FluidType water = ForgeMod.WATER_TYPE.get();
		if (depth >= 0.0 && depth > self.getFluidTypeHeight(water)) {
			this.setFluidTypeHeight(water, depth);
		}
		// Players are taken along where they move, in PlayerMixin.
		if (depth >= 0.0 && !(self instanceof Player) && self.isPushedByFluid()) {
			self.setDeltaMovement(self.getDeltaMovement().add(TinyWater.current(self.level(), box).scale(0.014 * TinySize.TINY_SCALE)));
		}
	}

	@Inject(method = "updateFluidOnEyes", at = @At("TAIL"))
	private void shrinkbeyond$headUnder(CallbackInfo info) {
		Entity self = (Entity) (Object) this;
		if (TinySize.fitsInTinyPlaces(self) && TinyWater.covers(self.level(), self.getEyePosition())) {
			this.forgeFluidTypeOnEyes = ForgeMod.WATER_TYPE.get();
		}
	}
}
