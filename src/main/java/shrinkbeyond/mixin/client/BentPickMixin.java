package shrinkbeyond.mixin.client;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.client.WorldBend;

/** The crosshair points at what is on screen, also when the world is bent. */
@Mixin(Entity.class)
abstract class BentPickMixin {
	@Inject(method = "pick", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$aimAlongTheBend(double range, float partialTick, boolean fluids, CallbackInfoReturnable<HitResult> hit) {
		HitResult bent = WorldBend.pick((Entity) (Object) this, range, partialTick, fluids);
		if (bent != null) {
			hit.setReturnValue(bent);
		}
	}
}
