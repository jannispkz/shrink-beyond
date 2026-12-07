package shrinkbeyond.depth;

import com.mojang.serialization.MapCodec;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;

/** A white floor, and now and then a glowing hole in it. */
public class WhiteGenerator extends DepthGenerator {
	public static final MapCodec<WhiteGenerator> CODEC = codec(WhiteGenerator::new);

	public static final int FLOOR = 64;
	/** There is one hole in every square this big. */
	public static final int CELL = 64;
	private static final int BOTTOM = 40;
	/** Whoever falls this deep into the light is on the way home. */
	static final int HOME = 52;

	public WhiteGenerator(Holder<Biome> biome) {
		super(biome);
	}

	@Override
	protected MapCodec<? extends ChunkGenerator> codec() {
		return CODEC;
	}

	/** The first of the two by two blocks that are missing, never close to the corner of the square, where players arrive. */
	public static BlockPos hole(int cellX, int cellZ) {
		RandomSource random = Scatter.random(cellX, 0, cellZ, 80);
		return new BlockPos(cellX * CELL + 22 + random.nextInt(20), FLOOR, cellZ * CELL + 22 + random.nextInt(20));
	}

	@Override
	public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random, StructureManager structures, ChunkAccess chunk) {
		return CompletableFuture.supplyAsync(() -> {
			BlockPos hole = hole(Math.floorDiv(chunk.getPos().getMinBlockX(), CELL), Math.floorDiv(chunk.getPos().getMinBlockZ(), CELL));
			for (int z = 0; z < 16; z++) {
				for (int x = 0; x < 16; x++) {
					int awayX = chunk.getPos().getBlockX(x) - hole.getX();
					int awayZ = chunk.getPos().getBlockZ(z) - hole.getZ();
					boolean open = (awayX | awayZ) >> 1 == 0;
					boolean nearby = awayX >= -1 && awayX <= 2 && awayZ >= -1 && awayZ <= 2;
					if (!open) {
						place(chunk, x, FLOOR, z, nearby ? DepthBlocks.WHITE_EDGE.get() : DepthBlocks.WHITE.get());
					}
					if (nearby) {
						for (int y = BOTTOM; y < (open ? BOTTOM + 1 : FLOOR); y++) {
							place(chunk, x, y, z, DepthBlocks.LIGHT.get());
						}
					}
				}
			}
			return chunk;
		}, Util.backgroundExecutor());
	}

	private static void place(ChunkAccess chunk, int x, int y, int z, Block block) {
		chunk.getSections()[y >> 4].setBlockState(x, y & 15, z, block.defaultBlockState(), false);
	}
}
