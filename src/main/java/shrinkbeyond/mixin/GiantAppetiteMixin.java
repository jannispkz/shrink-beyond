package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import shrinkbeyond.giant.GiantSize;

/**
 * A giant's stomach and food are as big as the rest of them, so hunger goes as it does for anyone. The game charges
 * running and swimming by the distance, and a giant's strokes carry them further, so that distance counts for less.
 */
@Mixin(ServerPlayer.class)
abstract class GiantAppetiteMixin {
	@ModifyArg(method = "checkMovementStatistics(DDD)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;causeFoodExhaustion(F)V"))
	private float shrinkbeyond$countStrides(float exhaustion) {
		return (float) (exhaustion / GiantSize.pace((ServerPlayer) (Object) this));
	}
}
