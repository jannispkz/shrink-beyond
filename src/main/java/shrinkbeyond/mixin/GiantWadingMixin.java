package shrinkbeyond.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.giant.GiantSize;

@Mixin(LivingEntity.class)
abstract class GiantWadingMixin {
	@Shadow
	protected abstract boolean isAffectedByFluids();

	/**
	 * Water that only reaches up a giant's legs does not slow them down. The game asks the same question to decide
	 * whether anyone can jump at all, so only the one about moving is answered differently.
	 */
	@Redirect(method = "shouldTravelInFluid", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isAffectedByFluids()Z"))
	private boolean shrinkbeyond$wade(LivingEntity entity) {
		return this.isAffectedByFluids() && !GiantSize.isWading(entity);
	}
}
