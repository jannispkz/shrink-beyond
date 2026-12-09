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
import shrinkbeyond.interact.Bunks;
import shrinkbeyond.size.TinySize;

@Mixin(Camera.class)
abstract class RoomBunkCameraMixin {
	@Shadow
	public abstract Vec3 getPosition();

	@Shadow
	protected abstract void setPosition(Vec3 position);

	/** In bed the eyes are raised by part of a block, which from a bunk is up inside the shelf above. */
	@Inject(method = "setup", at = @At("RETURN"))
	private void shrinkbeyond$lowInBunk(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float partialTick, CallbackInfo info) {
		if (!detached && entity instanceof LivingEntity sleeper && sleeper.getSleepingPos().filter(pos -> Bunks.isBunk(sleeper, pos)).isPresent()) {
			this.setPosition(this.getPosition().add(0.0, -0.3 * (1.0 - TinySize.scaleOf(sleeper)), 0.0));
		}
	}
}
