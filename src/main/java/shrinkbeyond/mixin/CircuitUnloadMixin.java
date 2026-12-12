package shrinkbeyond.mixin;

import java.util.Queue;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A chunk that is wanted again just before it is put away leaves its turn in the line, and goes to the back of it for as
 * long as it is still loading. A server that stops goes through that line until it is empty, without giving the chunk
 * time to load, so it would never be done. The chunks of the hidden world come and go a lot, so each time only the ones
 * that were already in line get their turn.
 */
@Mixin(ChunkMap.class)
abstract class CircuitUnloadMixin {
	/** How many are left to go, or -1 before the first one. */
	@Unique
	private int shrinkbeyond$inLine;

	@Inject(method = "processUnloads", at = @At("HEAD"))
	private void shrinkbeyond$startLine(BooleanSupplier hasTime, CallbackInfo info) {
		this.shrinkbeyond$inLine = -1;
	}

	/** Another mod may have the same idea, and then its way will do. */
	@Redirect(method = "processUnloads", at = @At(value = "INVOKE", target = "Ljava/util/Queue;poll()Ljava/lang/Object;"), require = 0)
	private Object shrinkbeyond$next(Queue<Runnable> line) {
		if (this.shrinkbeyond$inLine < 0) {
			this.shrinkbeyond$inLine = line.size();
		}
		if (this.shrinkbeyond$inLine == 0) {
			return null;
		}
		this.shrinkbeyond$inLine--;
		return line.poll();
	}
}
