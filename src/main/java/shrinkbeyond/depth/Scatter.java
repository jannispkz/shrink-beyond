package shrinkbeyond.depth;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.phys.Vec3;

/** Spreads round things over a world: at most one in every cube, and never outside of it. */
final class Scatter {
	static final int CUBE = 32;

	interface BlockConsumer {
		void accept(int x, int y, int z);
	}

	private Scatter() {
	}

	static RandomSource random(int cubeX, int cubeY, int cubeZ, int salt) {
		RandomSource random = RandomSource.create(Mth.getSeed(cubeX, cubeY, cubeZ) * 31L + salt);
		random.nextInt();
		return random;
	}

	static Vec3 centre(int cubeX, int cubeY, int cubeZ, double radius, RandomSource random) {
		double room = CUBE / 2.0 - radius - 1.0;
		return new Vec3(
			(cubeX + 0.5) * CUBE + Mth.nextDouble(random, -room, room),
			(cubeY + 0.5) * CUBE + Mth.nextDouble(random, -room, room),
			(cubeZ + 0.5) * CUBE + Mth.nextDouble(random, -room, room)
		);
	}

	/** Every block that a chunk and one layer of cubes have in common. */
	static void forEachBlock(ChunkAccess chunk, int cubeY, BlockConsumer consumer) {
		for (int y = cubeY * CUBE; y < (cubeY + 1) * CUBE; y++) {
			for (int z = 0; z < 16; z++) {
				for (int x = 0; x < 16; x++) {
					consumer.accept(chunk.getPos().getBlockX(x), y, chunk.getPos().getBlockZ(z));
				}
			}
		}
	}
}
