package shrinkbeyond.giant;

import com.mojang.serialization.MapCodec;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import shrinkbeyond.depth.DepthGenerator;

/** Space is empty, apart from the floor nobody can see. */
public class OrbitGenerator extends DepthGenerator {
	public static final MapCodec<OrbitGenerator> CODEC = codec(OrbitGenerator::new);

	public OrbitGenerator(Holder<Biome> biome) {
		super(biome);
	}

	@Override
	protected MapCodec<? extends ChunkGenerator> codec() {
		return CODEC;
	}

	@Override
	public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random, StructureManager structures, ChunkAccess chunk) {
		BlockState floor = GiantContent.FLOOR.get().defaultBlockState();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				chunk.setBlockState(pos.set(chunk.getPos().getBlockX(x), Orbit.FLOOR - 1, chunk.getPos().getBlockZ(z)), floor, false);
			}
		}
		return CompletableFuture.completedFuture(chunk);
	}
}
