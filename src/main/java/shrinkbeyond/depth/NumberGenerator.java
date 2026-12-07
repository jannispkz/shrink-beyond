package shrinkbeyond.depth;

import com.mojang.serialization.MapCodec;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import shrinkbeyond.depth.block.NumberBlock;

/** Plains and towers of ones and zeros. */
public class NumberGenerator extends DepthGenerator {
	public static final MapCodec<NumberGenerator> CODEC = codec(NumberGenerator::new);

	private static final int BOTTOM = 56;
	private static final int GROUND = 64;
	private static final int TOWER = 8;

	public NumberGenerator(Holder<Biome> biome) {
		super(biome);
	}

	@Override
	protected MapCodec<? extends ChunkGenerator> codec() {
		return CODEC;
	}

	@Override
	public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random, StructureManager structures, ChunkAccess chunk) {
		return CompletableFuture.supplyAsync(() -> {
			for (int z = 0; z < 16; z++) {
				for (int x = 0; x < 16; x++) {
					int blockX = chunk.getPos().getBlockX(x);
					int blockZ = chunk.getPos().getBlockZ(z);
					int top = top(blockX, blockZ);
					for (int y = BOTTOM; y <= top; y++) {
						chunk.getSections()[y >> 4].setBlockState(x, y & 15, z, number(blockX, y, blockZ), false);
					}
				}
			}
			return chunk;
		}, Util.backgroundExecutor());
	}

	private static int top(int x, int z) {
		RandomSource random = Scatter.random(Math.floorDiv(x, TOWER), 0, Math.floorDiv(z, TOWER), 70);
		int insideX = Math.floorMod(x, TOWER);
		int insideZ = Math.floorMod(z, TOWER);
		int edge = Math.min(Math.min(insideX, TOWER - 1 - insideX), Math.min(insideZ, TOWER - 1 - insideZ));
		boolean tower = random.nextInt(9) == 0 && edge > 0;
		return tower ? GROUND + 4 + random.nextInt(36) : GROUND + (random.nextInt(5) == 0 ? 1 : 0);
	}

	private static BlockState number(int x, int y, int z) {
		int kind = (int) Math.floorMod(Mth.getSeed(x, y, z) >> 16, NumberBlock.KINDS);
		return DepthBlocks.NUMBER.get().defaultBlockState().setValue(NumberBlock.KIND, kind);
	}
}
