package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.circuit.Circuits;

/** Little machines in a chunk where nothing goes on stand still, also when others close by do not. */
@Mixin(ServerLevel.class)
abstract class CircuitPauseMixin {
	@Inject(method = {"shouldTickBlocksAt(J)Z", "isPositionTickingWithEntitiesLoaded(J)Z"}, at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$standStill(long chunk, CallbackInfoReturnable<Boolean> info) {
		if (info.getReturnValue() && Circuits.isPaused((ServerLevel) (Object) this, chunk)) {
			info.setReturnValue(false);
		}
	}

	/** Little TNT that burns there waits as well. */
	@Inject(method = "tickNonPassenger", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$standStill(Entity entity, CallbackInfo info) {
		if (Circuits.isPaused((ServerLevel) (Object) this, entity.chunkPosition().toLong())) {
			info.cancel();
		}
	}
}
