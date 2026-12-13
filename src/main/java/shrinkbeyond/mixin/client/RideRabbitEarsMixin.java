package shrinkbeyond.mixin.client;

import net.minecraft.client.model.RabbitModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.world.entity.animal.Rabbit;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.wild.Rides;

/** A rabbit with someone tiny on its back lets its ears hang out to the sides. They would see nothing else otherwise. */
@Mixin(RabbitModel.class)
abstract class RideRabbitEarsMixin {
	@Unique
	private static final float SHRINKBEYOND$HANGING = 1.8F;

	@Shadow
	@Final
	private ModelPart rightEar;

	@Shadow
	@Final
	private ModelPart leftEar;

	@Inject(method = "setupAnim(Lnet/minecraft/world/entity/animal/Rabbit;FFFFF)V", at = @At("TAIL"))
	private void shrinkbeyond$lowerEars(Rabbit rabbit, float walk, float pace, float age, float yaw, float pitch, CallbackInfo info) {
		boolean rides = Rides.rider(rabbit) != null;
		shrinkbeyond$hang(this.leftEar, 1.0F, rides);
		shrinkbeyond$hang(this.rightEar, -1.0F, rides);
	}

	/** Turns an ear around the spot where it grows out of the head. It normally turns around the neck. */
	@Unique
	private static void shrinkbeyond$hang(ModelPart ear, float side, boolean down) {
		PartPose rest = ear.getInitialPose();
		ear.setPos(rest.x, rest.y, rest.z);
		ear.zRot = rest.zRot;
		if (down) {
			Vector3f before = new Vector3f(side * 2.0F, -3.6F, -0.5F).rotate(new Quaternionf().rotationZYX(ear.zRot, ear.yRot, ear.xRot));
			ear.zRot = side * SHRINKBEYOND$HANGING;
			Vector3f after = new Vector3f(side * 1.5F, -4.0F, -0.5F).rotate(new Quaternionf().rotationZYX(ear.zRot, ear.yRot, ear.xRot));
			ear.setPos(rest.x + before.x - after.x, rest.y + before.y - after.y, rest.z + before.z - after.z);
		}
	}
}
