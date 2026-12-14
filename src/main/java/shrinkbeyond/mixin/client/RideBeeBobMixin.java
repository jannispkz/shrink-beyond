package shrinkbeyond.mixin.client;

import net.minecraft.client.model.animal.bee.BeeModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.BeeRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.Drawn;
import shrinkbeyond.wild.Rides;

/** A bee bobs up and down in the air, only to the eye. Its back would go right through someone who sits on it. */
@Mixin(BeeModel.class)
abstract class RideBeeBobMixin {
	@Shadow
	@Final
	protected ModelPart bone;

	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/BeeRenderState;)V", at = @At("TAIL"))
	private void shrinkbeyond$holdStill(BeeRenderState state, CallbackInfo info) {
		Entity bee = Drawn.of(state);
		if (bee != null && Rides.rider(bee) != null) {
			this.bone.y = this.bone.getInitialPose().y();
			this.bone.xRot = 0.0F;
		}
	}
}
