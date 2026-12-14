package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.giant.GiantSize;

/** A giant who aims at the face of another is as close as it looks. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class GiantHitCheckMixin {
	@Shadow
	public ServerPlayer player;

	@Redirect(method = {"handleInteract", "handleAttack"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;"))
	private AABB shrinkbeyond$asCloseAsTheyLook(Entity target) {
		return GiantSize.bodyToHit(target, this.player, this.player.getEyePosition());
	}
}
