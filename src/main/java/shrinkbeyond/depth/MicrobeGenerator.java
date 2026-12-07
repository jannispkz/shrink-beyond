package shrinkbeyond.depth;

import com.mojang.serialization.MapCodec;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Dark red soup between a soft floor and a soft ceiling, full of drifting cells. */
public class MicrobeGenerator extends DepthGenerator {
	public static final MapCodec<MicrobeGenerator> CODEC = codec(MicrobeGenerator::new);

	private static final int HEIGHT = 128;
	private static final SimplexNoise NOISE = new SimplexNoise(RandomSource.create(1676));

	public MicrobeGenerator(Holder<Biome> biome) {
		super(biome);
	}

	@Override
	protected MapCodec<? extends ChunkGenerator> codec() {
		return CODEC;
	}

	@Override
	public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random, StructureManager structures, ChunkAccess chunk) {
		return CompletableFuture.supplyAsync(() -> {
			fill(chunk);
			return chunk;
		}, Util.backgroundExecutor());
	}

	private static void fill(ChunkAccess chunk) {
		for (int section = 0; section < HEIGHT / 16; section++) {
			fillSection(chunk, section, Blocks.WATER.defaultBlockState());
		}
		for (int i = 0; i < 256; i++) {
			int x = chunk.getPos().getBlockX(i & 15);
			int z = chunk.getPos().getBlockZ(i >> 4);
			double hills = NOISE.getValue(x / 60.0, z / 60.0) * 7.0 + NOISE.getValue(x / 17.0, z / 17.0) * 2.5;
			// Here and there the floor and the ceiling pull a thick string between them.
			double string = Math.max(0.0, NOISE.getValue(x / 34.0 + 500.0, z / 34.0) - 0.62) * 260.0;
			int floor = Mth.floor(13.0 + hills + string);
			int ceiling = Mth.floor(HEIGHT - 14.0 - NOISE.getValue(x / 50.0 + 900.0, z / 50.0) * 8.0 - string);
			for (int y = 0; y < HEIGHT; y++) {
				if (y < floor || y > ceiling) {
					set(chunk, x, y, z, DepthBlocks.GOO.get().defaultBlockState());
				}
			}
		}
		for (int layer = 0; layer < HEIGHT / Scatter.CUBE; layer++) {
			Cell cell = Cell.at(chunk.getPos().x >> 1, layer, chunk.getPos().z >> 1);
			if (cell != null) {
				Scatter.forEachBlock(chunk, layer, (x, y, z) -> {
					BlockState state = cell.state(x + 0.5 - cell.centre.x, y + 0.5 - cell.centre.y, z + 0.5 - cell.centre.z);
					if (state != null && isWater(chunk, x, y, z)) {
						set(chunk, x, y, z, state);
					}
				});
			}
		}
	}

	private static boolean isWater(ChunkAccess chunk, int x, int y, int z) {
		return chunk.getSections()[y >> 4].getBlockState(x & 15, y & 15, z & 15).is(Blocks.WATER);
	}

	private static void set(ChunkAccess chunk, int x, int y, int z, BlockState state) {
		chunk.getSections()[y >> 4].setBlockState(x & 15, y & 15, z & 15, state, false);
	}

	/** @param axis which way a red blood cell is turned, or null for the round ones with a core */
	private record Cell(Vec3 centre, double radius, @Nullable Vec3 axis, Vec3 core) {
		@Nullable
		static Cell at(int cubeX, int cubeY, int cubeZ) {
			RandomSource random = Scatter.random(cubeX, cubeY, cubeZ, 5);
			float kind = random.nextFloat();
			if (kind > 0.62F) {
				return null;
			}
			double radius = kind < 0.4F ? 6.0 + random.nextDouble() * 4.5 : 7.0 + random.nextDouble() * 4.0;
			Vec3 centre = Scatter.centre(cubeX, cubeY, cubeZ, radius, random);
			Vec3 direction = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
			return new Cell(centre, radius, kind < 0.4F ? direction : null, direction.scale(radius * 0.3));
		}

		@Nullable
		BlockState state(double x, double y, double z) {
			double squared = x * x + y * y + z * z;
			if (squared > this.radius * this.radius) {
				return null;
			}
			if (this.axis != null) {
				// A round cushion with a dent on both sides.
				double height = x * this.axis.x + y * this.axis.y + z * this.axis.z;
				double out = Math.min(1.0, (squared - height * height) / (this.radius * this.radius));
				double thickness = this.radius * Math.sqrt(1.0 - out) * (0.12 + 2.1 * out - 1.2 * out * out) * 0.75;
				return Math.abs(height) <= Math.max(0.6, thickness) ? DepthBlocks.RED_CELL.get().defaultBlockState() : null;
			}
			if (squared > (this.radius - 1.1) * (this.radius - 1.1)) {
				return DepthBlocks.MEMBRANE.get().defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
			}
			double coreRadius = this.radius * 0.32;
			return this.core.distanceToSqr(x, y, z) < coreRadius * coreRadius ? DepthBlocks.CORE.get().defaultBlockState() : null;
		}
	}
}
