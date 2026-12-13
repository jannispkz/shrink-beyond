package shrinkbeyond.mixin.client;

import net.minecraft.client.model.ChickenModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.wild.Rides;

/** A chicken with someone tiny on its back sticks its head out to the front, where they can look over it. */
@Mixin(ChickenModel.class)
abstract class RideChickenHeadMixin {
	@Shadow
	@Final
	private ModelPart head;

	@Shadow
	@Final
	private ModelPart beak;

	@Shadow
	@Final
	private ModelPart redThing;

	@Inject(method = "setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V", at = @At("TAIL"))
	private void shrinkbeyond$stretchNeck(Entity chicken, float walk, float pace, float age, float yaw, float pitch, CallbackInfo info) {
		boolean rides = Rides.rider(chicken) != null;
		shrinkbeyond$lower(this.head, rides);
		shrinkbeyond$lower(this.beak, rides);
		shrinkbeyond$lower(this.redThing, rides);
	}

	@Unique
	private static void shrinkbeyond$lower(ModelPart part, boolean down) {
		PartPose rest = part.getInitialPose();
		part.setPos(rest.x, rest.y + (down ? 4.4F : 0.0F), rest.z - (down ? 0.9F : 0.0F));
	}
}
