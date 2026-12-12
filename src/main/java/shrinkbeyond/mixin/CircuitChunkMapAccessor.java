package shrinkbeyond.mixin;

import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ChunkMap.class)
public interface CircuitChunkMapAccessor {
	@Accessor("level")
	ServerLevel shrinkbeyond$level();

	@Invoker("scheduleUnload")
	void shrinkbeyond$scheduleUnload(long pos, ChunkHolder chunk);

	@Invoker("processUnloads")
	void shrinkbeyond$processUnloads(BooleanSupplier hasTime);
}
