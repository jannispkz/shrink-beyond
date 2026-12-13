package shrinkbeyond.mixin.client;

import net.minecraft.client.Camera;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class RoomBunkCameraMixin {
	@Shadow
	public abstract Vec3 getPosition();

	@Shadow
	protected abstract void setPosition(Vec3 position);

	/**
	 * In bed the game raises the eyes by part of a block, which for someone tiny is far above them, or inside the shelf
	 * above a bunk. And it draws them from their feet on with distances it does not scale, so their head is not where they are.
	 */
	@Inject(method = "setup", at = @At("RETURN"))
	private void shrinkbeyond$lowInBed(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float partialTick, CallbackInfo info) {
		if (!detached && entity instanceof LivingEntity sleeper && sleeper.isSleeping() && sleeper.getScale() < 1.0F) {
			double scale = sleeper.getScale();
			Vec3 low = this.getPosition().add(0.0, -0.3 * (1.0 - scale), 0.0);
			Direction head = sleeper.getBedOrientation();
			this.setPosition(head == null ? low : low.relative(head, 1.52 * scale - (sleeper.getEyeHeight(Pose.STANDING) - 0.1)));
		}
	}
}
