package shrinkbeyond.pixel;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCandleBlock;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The flames, smoke and sparks of little torches, candles, fires, campfires and furnaces. The real block makes them as
 * if it stood where the whole block of pixels is, and the client puts each one in its pixel and makes it that small.
 * Only the client ever sees any of it.
 */
public final class LittleAmbience {
	/** No more of the little things in one block than this show themselves at once, or a block of fire would be a fog. */
	private static final int MOST = 32;
	private static final double LITTLE = 1.0 / PixelGrid.SIZE;

	/** Where the particles made right now would be, and where they go. Null when they are left as they are. */
	@Nullable
	private static Vec3 from;
	private static Vec3 to;
	private static double shrink;

	private LittleAmbience() {
	}

	/** Whether the particles made right now belong to something little. */
	public static boolean isLittle() {
		return from != null;
	}

	/** Where a particle made at this spot goes, while {@link #isLittle}. */
	public static Vec3 place(Vec3 at) {
		return to.add(at.subtract(from).scale(shrink));
	}

	/** Lets what makes particles in a block at {@code pos} make little ones in this pixel instead. */
	public static void inPixel(BlockPos pos, BlockPos first, int index, Runnable maker) {
		Vec3 corner = new Vec3(first.getX() + (index & 15), first.getY() + (index >> 8), first.getZ() + (index >> 4 & 15));
		make(Vec3.atLowerCornerOf(pos), corner.scale(LITTLE), LITTLE, maker);
	}

	/** Little particles that stay where they are made, for what a little particle gives off itself. */
	public static void asTheyAre(Runnable maker) {
		make(Vec3.ZERO, Vec3.ZERO, 1.0, maker);
	}

	private static void make(Vec3 madeFrom, Vec3 movedTo, double size, Runnable maker) {
		from = madeFrom;
		to = movedTo;
		shrink = size;
		try {
			maker.run();
		} finally {
			from = null;
		}
	}

	/** The pixels of this block that have flames or smoke to show. */
	public static List<Integer> flames(PixelGrid grid) {
		List<Integer> flames = new ArrayList<>();
		if (!grid.hasBuilt(LittleAmbience::hasFlame)) {
			return flames;
		}
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			if (grid.pixel(i).isBuilt() && hasFlame(grid.get(i))) {
				flames.add(i);
			}
		}
		return flames;
	}

	/** The blocks of these kinds that are not lit make nothing of their own accord. */
	private static boolean hasFlame(BlockState state) {
		return state.getBlock() instanceof TorchBlock || state.getBlock() instanceof RedstoneTorchBlock
			|| state.getBlock() instanceof AbstractCandleBlock || state.getBlock() instanceof BaseFireBlock
			|| state.getBlock() instanceof CampfireBlock || state.getBlock() instanceof AbstractFurnaceBlock;
	}

	/** As often as the game asks a block to show itself. */
	static void animate(Level level, BlockPos pos, PixelGrid grid, RandomSource random) {
		List<Integer> flames = flames(grid);
		BlockPos first = new PixelRegion(pos, 0, 1).first();
		for (int i = 0; i < Math.min(MOST, flames.size()); i++) {
			int index = flames.get(flames.size() > MOST ? random.nextInt(flames.size()) : i);
			BlockState state = grid.get(index);
			inPixel(pos, first, index, () -> {
				if (state.getBlock() instanceof BaseFireBlock) {
					smoke(level, pos, random);
				} else {
					state.getBlock().animateTick(state, level, pos, random);
				}
			});
		}
	}

	/** What a fire on a floor gives off. The game's own fire looks at the blocks around it, which are not little ones. */
	private static void smoke(Level level, BlockPos pos, RandomSource random) {
		for (int i = 0; i < 3; i++) {
			level.addParticle(
				ParticleTypes.LARGE_SMOKE, pos.getX() + random.nextDouble(), pos.getY() + random.nextDouble() * 0.5 + 0.5,
				pos.getZ() + random.nextDouble(), 0.0, 0.0, 0.0
			);
		}
	}

	private static boolean isBurningCampfire(BlockState state) {
		return state.getBlock() instanceof CampfireBlock && state.getValue(CampfireBlock.LIT);
	}

	/** The column of smoke of a campfire, which it gives off every tick, as often as a big one does. */
	static void campfires(Level level, BlockPos pos, PixelGrid grid) {
		if (!grid.hasBuilt(LittleAmbience::isBurningCampfire)) {
			return;
		}
		RandomSource random = level.random;
		BlockPos first = new PixelRegion(pos, 0, 1).first();
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			BlockState state = grid.get(i);
			if (isBurningCampfire(state) && random.nextFloat() < 0.11F) {
				inPixel(pos, first, i, () -> {
					for (int puff = random.nextInt(2) + 2; puff > 0; puff--) {
						CampfireBlock.makeParticles(level, pos, state.getValue(CampfireBlock.SIGNAL_FIRE), false);
					}
				});
			}
		}
	}
}
