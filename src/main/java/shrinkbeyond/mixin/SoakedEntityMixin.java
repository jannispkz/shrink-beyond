package shrinkbeyond.mixin;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.level.material.Fluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.size.Soaked;

/** Lets something that is only drawn be in water. */
@Mixin(Entity.class)
abstract class SoakedEntityMixin implements Soaked {
	@Unique
	private boolean shrinkbeyond$soaked;

	@Override
	public void shrinkbeyond$setSoaked(boolean soaked) {
		this.shrinkbeyond$soaked = soaked;
	}

	@Redirect(method = "isInWater", at = @At(
		value = "INVOKE", target = "Lnet/minecraft/world/entity/EntityFluidInteraction;isInFluid(Lnet/minecraft/resources/ResourceKey;)Z"
	))
	private boolean shrinkbeyond$alsoWhenSoaked(EntityFluidInteraction fluids, ResourceKey<Fluid> water) {
		return this.shrinkbeyond$soaked || fluids.isInFluid(water);
	}
}
