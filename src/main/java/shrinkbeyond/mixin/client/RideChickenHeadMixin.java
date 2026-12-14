package shrinkbeyond.mixin.client;

import net.minecraft.client.model.animal.chicken.AdultChickenModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.ChickenRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.Drawn;
import shrinkbeyond.wild.Rides;

/** A chicken with someone tiny on its back sticks its head out to the front, where they can look over it. */
@Mixin(AdultChickenModel.class)
abstract class RideChickenHeadMixin {
	@Shadow
	@Final
	private ModelPart head;

	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/ChickenRenderState;)V", at = @At("TAIL"))
	private void shrinkbeyond$stretchNeck(ChickenRenderState state, CallbackInfo info) {
		Entity chicken = Drawn.of(state);
		if (chicken != null && Rides.rider(chicken) != null) {
			this.head.y += 4.4F;
			this.head.z -= 0.9F;
		}
	}
}
