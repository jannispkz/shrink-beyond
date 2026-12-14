package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.culling.Frustum;
import org.joml.FrustumIntersection;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.client.WorldBend;

/** What the bend brings into view has to be drawn too. */
@Mixin(Frustum.class)
abstract class BentFrustumMixin {
	@Shadow
	@Final
	private FrustumIntersection intersection;
	@Shadow
	private double camX;
	@Shadow
	private double camY;
	@Shadow
	private double camZ;

	@Inject(method = "cubeInFrustum(DDDDDD)I", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$seeAroundTheBend(
		double minX, double minY, double minZ, double maxX, double maxY, double maxZ, CallbackInfoReturnable<Integer> result
	) {
		if (result.getReturnValueI() >= 0
			&& WorldBend.isVisible(this.intersection, this.camX, this.camY, this.camZ, minX, minY, minZ, maxX, maxY, maxZ)) {
			result.setReturnValue(FrustumIntersection.INTERSECT);
		}
	}
}
