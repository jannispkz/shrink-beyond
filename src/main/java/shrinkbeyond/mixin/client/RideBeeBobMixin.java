package shrinkbeyond.mixin.client;

import net.minecraft.client.model.BeeModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.animal.Bee;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.wild.Rides;

/** A bee bobs up and down in the air, only to the eye. Its back would go right through someone who sits on it. */
@Mixin(BeeModel.class)
abstract class RideBeeBobMixin {
	@Shadow
	@Final
	private ModelPart bone;

	@Inject(method = "setupAnim(Lnet/minecraft/world/entity/animal/Bee;FFFFF)V", at = @At("TAIL"))
	private void shrinkbeyond$holdStill(Bee bee, float walk, float pace, float age, float yaw, float pitch, CallbackInfo info) {
		if (Rides.rider(bee) != null) {
			this.bone.y = this.bone.getInitialPose().y;
			this.bone.xRot = 0.0F;
		}
	}
}
