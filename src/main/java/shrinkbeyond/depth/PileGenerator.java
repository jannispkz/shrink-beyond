package shrinkbeyond.depth;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.Util;
import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/** Hills made of nothing but balls lying on top of each other. */
public class PileGenerator extends DepthGenerator {
	private static final int LAYERS = 4;
	private static final int BOTTOM = 60;
	private static final SimplexNoise HILLS = new SimplexNoise(RandomSource.create(7));

	private final Kind kind;

	public enum Kind {
		MARBLES(19, 8.5, 10.5, () -> DepthBlocks.MARBLES.stream().map(Supplier::get).toList()),
		FOAM(13, 4.5, 9.0, () -> List.of(DepthBlocks.FOAM.get()));

		final MapCodec<PileGenerator> codec = codec(biome -> new PileGenerator(biome, this));

		private final int spacing;
		private final double smallest;
		private final double biggest;
		private final Supplier<List<Block>> blocks;

		Kind(int spacing, double smallest, double biggest, Supplier<List<Block>> blocks) {
			this.spacing = spacing;
			this.smallest = smallest;
			this.biggest = biggest;
			this.blocks = blocks;
		}
	}

	private PileGenerator(Holder<Biome> biome, Kind kind) {
		super(biome);
		this.kind = kind;
	}

	@Override
	protected MapCodec<? extends ChunkGenerator> codec() {
		return this.kind.codec;
	}

	@Override
	public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random, StructureManager structures, ChunkAccess chunk) {
		return CompletableFuture.supplyAsync(() -> {
			int near = this.kind.spacing;
			int firstX = Math.floorDiv(chunk.getPos().getMinBlockX(), near) - 2;
			int firstZ = Math.floorDiv(chunk.getPos().getMinBlockZ(), near) - 2;
			for (int layer = 0; layer < LAYERS; layer++) {
				for (int x = firstX; x <= firstX + 4 + 16 / near; x++) {
					for (int z = firstZ; z <= firstZ + 4 + 16 / near; z++) {
						this.placeBall(chunk, x, layer, z);
					}
				}
			}
			return chunk;
		}, Util.backgroundExecutor());
	}

	private void placeBall(ChunkAccess chunk, int cellX, int layer, int cellZ) {
		RandomSource random = Scatter.random(cellX, layer, cellZ, this.kind.ordinal() + 40);
		double radius = Mth.nextDouble(random, this.kind.smallest, this.kind.biggest);
		// Every other layer lies in the dips of the one below.
		double x = (cellX + 0.5 * (layer & 1) + random.nextDouble() * 0.25) * this.kind.spacing;
		double z = (cellZ + 0.5 * (layer & 1) + random.nextDouble() * 0.25) * this.kind.spacing;
		double y = BOTTOM + layer * this.kind.spacing * 0.65 + random.nextDouble() * 4.0 + HILLS.getValue(x / 110.0, z / 110.0) * 14.0;
		List<Block> blocks = this.kind.blocks.get();
		BlockState state = blocks.get(random.nextInt(blocks.size())).defaultBlockState();

		int left = chunk.getPos().getMinBlockX();
		int back = chunk.getPos().getMinBlockZ();
		for (int blockX = Math.max(left, Mth.floor(x - radius)); blockX <= Math.min(left + 15, Mth.floor(x + radius)); blockX++) {
			for (int blockZ = Math.max(back, Mth.floor(z - radius)); blockZ <= Math.min(back + 15, Mth.floor(z + radius)); blockZ++) {
				for (int blockY = Mth.floor(y - radius); blockY <= Mth.floor(y + radius); blockY++) {
					if (Mth.lengthSquared(blockX + 0.5 - x, blockY + 0.5 - y, blockZ + 0.5 - z) < radius * radius) {
						chunk.getSections()[chunk.getSectionIndex(blockY)].setBlockState(blockX & 15, blockY & 15, blockZ & 15, state, false);
					}
				}
			}
		}
	}
}
