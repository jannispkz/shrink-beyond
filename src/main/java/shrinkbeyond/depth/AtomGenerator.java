package shrinkbeyond.depth;

import com.mojang.serialization.MapCodec;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.core.Holder;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;

/** A forest of floating spongy balls that goes on forever, even up and down. */
public class AtomGenerator extends DepthGenerator {
	public static final MapCodec<AtomGenerator> CODEC = codec(AtomGenerator::new);

	private static final int HEIGHT = 384;

	public AtomGenerator(Holder<Biome> biome) {
		super(biome);
	}

	@Override
	protected MapCodec<? extends ChunkGenerator> codec() {
		return CODEC;
	}

	@Override
	public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random, StructureManager structures, ChunkAccess chunk) {
		return CompletableFuture.supplyAsync(() -> {
			for (int layer = 0; layer < HEIGHT / Ball.SPACING; layer++) {
				Ball ball = Ball.at(chunk.getPos().x >> 1, layer, chunk.getPos().z >> 1);
				if (ball != null) {
					fill(chunk, layer, ball);
				}
			}
			return chunk;
		}, Util.backgroundExecutor());
	}

	private static void fill(ChunkAccess chunk, int layer, Ball ball) {
		BlockState sponge = DepthBlocks.SPONGES.get(ball.colour()).get().defaultBlockState();
		BlockState hole = DepthBlocks.HOLE.get().defaultBlockState();
		Scatter.forEachBlock(chunk, layer, (x, y, z) -> {
			if (ball.contains(x + 0.5, y + 0.5, z + 0.5)) {
				boolean inHole = ball.hole() && y + 0.5 > ball.centre().y && Math.abs(x + 0.5 - ball.centre().x) < 1.5 && Math.abs(z + 0.5 - ball.centre().z) < 1.5;
				BlockState state = !inHole ? sponge : y + 2 < ball.top() ? hole : Blocks.AIR.defaultBlockState();
				chunk.getSections()[y >> 4].setBlockState(x & 15, y & 15, z & 15, state, false);
			}
		});
	}
}
