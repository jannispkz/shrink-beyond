package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.play.LittleBeds;

/** The game only knows beds that are whole blocks, so little ones are looked for first. */
@Mixin(ServerPlayer.class)
abstract class LittleBedRespawnMixin {
	@Inject(method = "findRespawnPositionAndUseSpawnBlock", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$wakeByALittleBed(
		boolean keepInventory, TeleportTransition.PostTeleportTransition then, CallbackInfoReturnable<TeleportTransition> info
	) {
		TeleportTransition byBed = LittleBeds.respawn((ServerPlayer) (Object) this, keepInventory, then);
		if (byBed != null) {
			info.setReturnValue(byBed);
		}
	}
}
