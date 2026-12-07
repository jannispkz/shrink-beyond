package shrinkbeyond.depth;

import com.mojang.serialization.MapCodec;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;

/** Endless strings that wind through the dark, half of them along x and half of them along z. */
public class StringGenerator extends DepthGenerator {
	public static final MapCodec<StringGenerator> CODEC = codec(StringGenerator::new);

	private static final int HEIGHT = 384;
	private static final int SPACING = 26;
	private static final double RADIUS = 2.1;

	public StringGenerator(Holder<Biome> biome) {
		super(biome);
	}

	@Override
	protected MapCodec<? extends ChunkGenerator> codec() {
		return CODEC;
	}

	/** How high one string of a layer is at some point of its way, and how far to the side. */
	private record Bend(double y, double side) {
		static Bend of(int layer, int index, double along) {
			RandomSource random = Scatter.random(index, Math.floorMod(layer, Ball.LAYERS), 0, 60);
			double start = random.nextDouble() * Mth.TWO_PI;
			double wave = random.nextDouble() * Mth.TWO_PI;
			return new Bend((layer + 0.5) * Ball.SPACING + Math.sin(along / 19.0 + start) * 7.0, (index + 0.5) * SPACING + Math.sin(along / 31.0 + wave) * 8.0);
		}
	}

	/** On top of the closest string that runs along x. */
	static double[] standOn(double x, double z) {
		Bend bend = Bend.of(4, Mth.floor(z / SPACING), Mth.floor(x) + 0.5);
		return new double[] {Math.ceil(bend.y + RADIUS), bend.side};
	}

	@Override
	public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random, StructureManager structures, ChunkAccess chunk) {
		return CompletableFuture.supplyAsync(() -> {
			for (int layer = 0; layer < HEIGHT / Ball.SPACING; layer++) {
				boolean alongX = (layer & 1) == 0;
				int side = alongX ? chunk.getPos().getMinBlockZ() : chunk.getPos().getMinBlockX();
				int start = alongX ? chunk.getPos().getMinBlockX() : chunk.getPos().getMinBlockZ();
				for (int index = Math.floorDiv(side, SPACING) - 1; index <= Math.floorDiv(side, SPACING) + 1; index++) {
					for (int along = start; along < start + 16; along++) {
						placeSlice(chunk, Bend.of(layer, index, along + 0.5), alongX, along, side);
					}
				}
			}
			return chunk;
		}, Util.backgroundExecutor());
	}

	private static void placeSlice(ChunkAccess chunk, Bend bend, boolean alongX, int along, int chunkSide) {
		for (int side = Math.max(chunkSide, Mth.floor(bend.side - RADIUS)); side <= Math.min(chunkSide + 15, Mth.floor(bend.side + RADIUS)); side++) {
			for (int y = Mth.floor(bend.y - RADIUS); y <= Mth.floor(bend.y + RADIUS); y++) {
				if (Mth.lengthSquared(side + 0.5 - bend.side, y + 0.5 - bend.y) < RADIUS * RADIUS) {
					int x = alongX ? along : side;
					int z = alongX ? side : along;
					chunk.getSections()[y >> 4].setBlockState(x & 15, y & 15, z & 15, DepthBlocks.STRING.get().defaultBlockState(), false);
				}
			}
		}
	}
}
