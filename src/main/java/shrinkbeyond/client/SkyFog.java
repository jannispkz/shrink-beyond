package shrinkbeyond.client;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import org.jetbrains.annotations.Nullable;

/** The fog of the sky, where it is another than that of the land. */
public interface SkyFog {
	/** Null where the sky has the same fog as everything else. */
	@Nullable
	GpuBufferSlice shrinkbeyond$skyFog();
}
