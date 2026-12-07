package shrinkbeyond.depth;

import com.mojang.serialization.MapCodec;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import shrinkbeyond.pixel.Pixels;

/** Flat pixels as far as you can see, with a bottomless gap between each of them. */
public class GapGenerator extends DepthGenerator {
	public static final MapCodec<GapGenerator> CODEC = codec(GapGenerator::new);

	/** How wide one pixel is, including the gap next to it. */
	public static final int PIXEL = 64;
	/** The gap covers this many blocks on one side of the edge and one less on the other. */
	static final int HALF_GAP = 4;
	public static final int SURFACE = 250;
	/** Light reaches this far down, then it is completely dark, and then something starts to glow. */
	private static final int DARK = SURFACE - 64;
	private static final int GLOW = SURFACE - 110;

	private static final SimplexNoise NOISE = new SimplexNoise(RandomSource.create(16));

	public GapGenerator(Holder<Biome> biome) {
		super(biome);
	}

	@Override
	protected MapCodec<? extends ChunkGenerator> codec() {
		return CODEC;
	}

	static boolean isGap(int x, int z) {
		int insideX = Math.floorMod(x, PIXEL);
		int insideZ = Math.floorMod(z, PIXEL);
		return insideX < HALF_GAP || insideX > PIXEL - HALF_GAP || insideZ < HALF_GAP || insideZ > PIXEL - HALF_GAP;
	}

	@Override
	public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random, StructureManager structures, ChunkAccess chunk) {
		return onMainThread(Depth.GAP, gap -> GapMaterials.get(gap).at(chunk.getPos().getMinBlockX())).thenApplyAsync(material -> {
			fill(chunk, material);
			return chunk;
		}, Util.backgroundExecutor());
	}

	private static void fill(ChunkAccess chunk, BlockState material) {
		BlockState below = Pixels.below(material);
		boolean hasGap = false;
		for (int i = 0; i < 256; i++) {
			hasGap |= isNearGap(chunk.getPos().getBlockX(i & 15), chunk.getPos().getBlockZ(i >> 4));
		}

		LevelChunkSection[] sections = chunk.getSections();
		for (int index = 0; index < sections.length; index++) {
			int bottom = chunk.getSectionYFromSectionIndex(index) * 16;
			if (bottom > SURFACE + 8) {
				break;
			}
			if (!hasGap && bottom + 16 < SURFACE - 4) {
				fillSection(chunk, index, below);
				continue;
			}
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						BlockState state = at(chunk.getPos().getBlockX(x), bottom + y, chunk.getPos().getBlockZ(z), material, below);
						if (!state.isAir()) {
							sections[index].setBlockState(x, y, z, state, false);
						}
					}
				}
			}
		}
	}

	private static boolean isNearGap(int x, int z) {
		return isGap(x - 1, z) || isGap(x + 1, z) || isGap(x, z - 1) || isGap(x, z + 1);
	}

	/** The highest block of the pixel here. Pixels are flat, only a bit worn down at the edges. */
	private static int height(int x, int z) {
		int insideX = Math.floorMod(x, PIXEL);
		int insideZ = Math.floorMod(z, PIXEL);
		int edge = Math.min(Math.min(insideX, PIXEL - insideX), Math.min(insideZ, PIXEL - insideZ));
		return edge == HALF_GAP ? SURFACE - 1 : SURFACE;
	}

	private static BlockState at(int x, int y, int z, BlockState material, BlockState below) {
		if (isGap(x, z)) {
			return y == DARK ? DepthBlocks.HOLE.get().defaultBlockState()
				: y < SURFACE - 3 ? DepthBlocks.SHADE.get().defaultBlockState()
				: Blocks.AIR.defaultBlockState();
		}
		int height = height(x, z);
		if (y > height) {
			return Blocks.AIR.defaultBlockState();
		}
		if (y < GLOW && isNearGap(x, z)) {
			double glow = (GLOW - y) / 190.0;
			if (NOISE.getValue(x / 11.0, y / 17.0, z / 11.0) > 1.0 - glow * 1.7) {
				return DepthBlocks.GOO.get().defaultBlockState();
			}
		}
		return y == height ? material : below;
	}
}
