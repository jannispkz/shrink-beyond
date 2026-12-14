package shrinkbeyond.mixin.client;

import net.minecraft.client.model.animal.rabbit.RabbitModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.RabbitRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.Drawn;
import shrinkbeyond.wild.Rides;

/** A rabbit with someone tiny on its back lets its ears hang out to the sides. They would see nothing else otherwise. */
@Mixin(RabbitModel.class)
abstract class RideRabbitEarsMixin {
	@Unique
	private static final float SHRINKBEYOND$HANGING = 1.8F;

	@Shadow
	@Final
	private ModelPart head;

	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/RabbitRenderState;)V", at = @At("TAIL"))
	private void shrinkbeyond$lowerEars(RabbitRenderState state, CallbackInfo info) {
		Entity rabbit = Drawn.of(state);
		if (rabbit != null && Rides.rider(rabbit) != null) {
			this.head.getChild("left_ear").zRot += SHRINKBEYOND$HANGING;
			this.head.getChild("right_ear").zRot -= SHRINKBEYOND$HANGING;
		}
	}
}
