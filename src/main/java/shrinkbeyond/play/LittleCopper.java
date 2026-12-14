package shrinkbeyond.play;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;

/**
 * Copper weathers by the game's own rules, also when it is little or dug into. Every little copper block gets its turn
 * at the random tick of the block of pixels, and what is left of a big one ages all at once, as it did before.
 */
public final class LittleCopper {
	/** How often a random tick makes copper try, and how far it looks around for other copper, as in the game. */
	private static final float CHANCE = 0.05688889F;
	private static final int REACH = 4;

	private LittleCopper() {
	}

	public static void randomTick(ServerLevel level, BlockPos pos, RandomSource random) {
		if (!(level.getBlockEntity(pos) instanceof PixelBlockEntity entity)) {
			return;
		}
		PixelGrid grid = entity.grid();
		if (grid.counts().keySet().stream().noneMatch(LittleCopper::weathers) || !level.isAreaLoaded(pos, REACH)) {
			return;
		}
		PixelLevel pixels = new PixelLevel(level);
		BlockPos first = new PixelRegion(pos, 0, 1).first();
		Set<Pixel> dug = new LinkedHashSet<>();
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			Pixel pixel = grid.pixel(i);
			if (!weathers(pixel.state())) {
				continue;
			}
			if (pixel.state().getBlock() instanceof ChestBlock && LittleStores.viewers(level, pos, i) > 0) {
				// Not while somebody has it open.
				continue;
			}
			if (!pixel.isBuilt()) {
				dug.add(pixel);
			} else if (random.nextFloat() < CHANCE) {
				BlockPos at = first.offset(i & 15, i >> 8, i >> 4 & 15);
				aged(pixel.state(), at, other -> pixels.pixel(other).state(), random).ifPresent(next -> pixels.set(at, Pixel.built(next)));
			}
		}
		for (Pixel old : dug) {
			if (random.nextFloat() >= CHANCE) {
				continue;
			}
			// What is left of a big block looks around among blocks, as it did when it was whole.
			aged(old.state(), pos, other -> blockAt(level, other), random).ifPresent(next -> {
				for (int i = 0; i < PixelGrid.VOLUME; i++) {
					if (grid.pixel(i) == old) {
						pixels.set(first.offset(i & 15, i >> 8, i >> 4 & 15), Pixel.natural(next));
					}
				}
			});
		}
		if (pixels.after().isEmpty()) {
			return;
		}
		pixels.updateNeighbours();
		pixels.write();
	}

	private static BlockState blockAt(ServerLevel level, BlockPos pos) {
		BlockState material = Pixels.material(level, pos);
		return material.isAir() ? level.getBlockState(pos) : material;
	}

	/**
	 * Waxed copper and fully weathered copper stay as they are. The top of a door goes along with the bottom, and the
	 * right half of a double chest with the left.
	 */
	private static boolean weathers(BlockState state) {
		return state.getBlock() instanceof WeatheringCopper && WeatheringCopper.getNext(state.getBlock()).isPresent()
			&& !(state.getBlock() instanceof DoorBlock && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER)
			&& !(state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) == ChestType.RIGHT);
	}

	/**
	 * What this copper turns into now, if anything. Copper near it that has weathered less holds it back, and copper that
	 * has weathered more spurs it on.
	 */
	private static Optional<BlockState> aged(BlockState state, BlockPos at, Function<BlockPos, BlockState> around, RandomSource random) {
		WeatheringCopper copper = (WeatheringCopper) state.getBlock();
		int age = copper.getAge().ordinal();
		int same = 0;
		int older = 0;
		for (BlockPos other : BlockPos.withinManhattan(at, REACH)) {
			if (other.distManhattan(at) > REACH) {
				break;
			}
			if (!other.equals(at) && around.apply(other).getBlock() instanceof WeatheringCopper near) {
				if (near.getAge().ordinal() < age) {
					return Optional.empty();
				}
				if (near.getAge().ordinal() > age) {
					older++;
				} else {
					same++;
				}
			}
		}
		float share = (float) (older + 1) / (older + same + 1);
		return random.nextFloat() < share * share * copper.getChanceModifier() ? copper.getNext(state) : Optional.empty();
	}
}
