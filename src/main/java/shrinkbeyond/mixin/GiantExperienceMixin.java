package shrinkbeyond.mixin;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.giant.GiantSize;

/**
 * Experience goes to whoever it is close to. The game measures that to the middle of a body, which on a giant is far up
 * in the air, so for them it is measured to the closest part of them.
 */
@Mixin(ExperienceOrb.class)
abstract class GiantExperienceMixin {
	@Shadow
	private Player followingPlayer;

	@Inject(method = "scanForEntities", at = @At("TAIL"))
	private void shrinkbeyond$noticeGiants(CallbackInfo info) {
		if (this.followingPlayer != null) {
			return;
		}
		ExperienceOrb orb = (ExperienceOrb) (Object) this;
		for (Player player : orb.level().players()) {
			if (GiantSize.isGiant(player) && !player.isSpectator() && player.getBoundingBox().distanceToSqr(orb.position()) < 64.0) {
				this.followingPlayer = player;
				return;
			}
		}
	}

	@Inject(method = "tick", at = @At("HEAD"))
	private void shrinkbeyond$flyToGiants(CallbackInfo info) {
		if (this.followingPlayer == null || !GiantSize.isGiant(this.followingPlayer) || this.followingPlayer.isSpectator() || this.followingPlayer.isDeadOrDying()) {
			return;
		}
		ExperienceOrb orb = (ExperienceOrb) (Object) this;
		AABB body = this.followingPlayer.getBoundingBox();
		Vec3 at = orb.position();
		Vec3 way = new Vec3(Mth.clamp(at.x, body.minX, body.maxX), Mth.clamp(at.y, body.minY, body.maxY), Mth.clamp(at.z, body.minZ, body.maxZ)).subtract(at);
		double distance = way.length();
		if (distance > 0.0 && distance < 8.0) {
			double close = 1.0 - distance / 8.0;
			orb.setDeltaMovement(orb.getDeltaMovement().add(way.normalize().scale(close * close * 0.1 * GiantSize.pace(this.followingPlayer))));
		}
	}
}
