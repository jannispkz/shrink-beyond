package shrinkbeyond.mixin.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.giant.GiantHearing;
import shrinkbeyond.giant.GiantSize;

/** The biggest two sizes listen from down by their feet. They still turn their ears the way they look. */
@Mixin(SoundEngine.class)
abstract class GiantEarsMixin {
	@Redirect(method = "updateSource", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;position()Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 shrinkbeyond$listenDownThere(Camera camera) {
		Entity giant = camera.entity();
		return giant != null && GiantSize.isHuge(giant) ? GiantHearing.ears(giant.getPosition(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true))) : camera.position();
	}
}
