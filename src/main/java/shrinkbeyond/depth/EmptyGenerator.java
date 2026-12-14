package shrinkbeyond.depth;

import com.mojang.serialization.MapCodec;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;

/** Nothing at all. */
public class EmptyGenerator extends DepthGenerator {
	public static final MapCodec<EmptyGenerator> CODEC = codec(EmptyGenerator::new);

	public EmptyGenerator(Holder<Biome> biome) {
		super(biome);
	}

	@Override
	protected MapCodec<? extends ChunkGenerator> codec() {
		return CODEC;
	}

	@Override
	protected CompletableFuture<ChunkAccess> fill(ChunkAccess chunk) {
		return CompletableFuture.completedFuture(chunk);
	}
}
