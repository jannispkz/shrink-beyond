package shrinkbeyond.mixin.client;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.size.TinySize;

@Mixin(Camera.class)
abstract class RoomBunkCameraMixin {
	@Shadow
	public abstract Vec3 getPosition();

	@Shadow
	protected abstract void setPosition(Vec3 position);

	/** In bed the eyes are raised by part of a block, which for someone tiny is far above them, or inside the shelf above a bunk. */
	@Inject(method = "setup", at = @At("RETURN"))
	private void shrinkbeyond$lowInBed(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float partialTick, CallbackInfo info) {
		if (!detached && entity instanceof LivingEntity sleeper && sleeper.isSleeping()) {
			this.setPosition(this.getPosition().add(0.0, -0.3 * (1.0 - TinySize.scaleOf(sleeper)), 0.0));
		}
	}
}
