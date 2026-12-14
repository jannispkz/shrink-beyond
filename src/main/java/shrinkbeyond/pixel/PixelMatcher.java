package shrinkbeyond.pixel;

import com.google.common.collect.Iterables;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Continuation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.blockscan.BlockStateConsumer;
import net.minecraft.world.level.blockscan.OrderedBlockMatcher;

/** Looks for little blocks among pixels. The game's own way goes through the chunks, which know nothing of them. */
final class PixelMatcher extends OrderedBlockMatcher {
	private Iterable<BlockPos> positions;

	PixelMatcher(PixelLevel pixels, Iterable<BlockPos> positions) {
		super(pixels, positions);
		this.positions = positions;
	}

	/** Goes through them until told to stop, and says whether that happened. */
	private boolean search(Predicate<BlockState> wanted, BiPredicate<BlockPos, BlockState> stop) {
		for (BlockPos at : this.positions) {
			BlockState state = this.level.getBlockState(at);
			if (wanted.test(state) && stop.test(at, state)) {
				return true;
			}
		}
		return false;
	}

	@Override
	public OrderedBlockMatcher filterPos(Predicate<? super BlockPos> predicate) {
		this.positions = Iterables.filter(this.positions, predicate::test);
		return this;
	}

	@Override
	public boolean atLeastMatched(int n) {
		int[] count = {0};
		return this.search(this.statePredicate, (at, state) -> ++count[0] >= n);
	}

	@Override
	protected boolean anyMatched(Predicate<BlockState> predicate) {
		return this.search(predicate, (at, state) -> true);
	}

	@Override
	public void forEach(BiConsumer<BlockPos, BlockState> consumer) {
		this.search(this.statePredicate, (at, state) -> {
			consumer.accept(at, state);
			return false;
		});
	}

	@Override
	public boolean forEachUntil(BlockStateConsumer consumer) {
		return this.search(this.statePredicate, (at, state) -> consumer.apply(at, state) == Continuation.ABORT);
	}

	@Override
	public Optional<BlockPos> findFirst() {
		return this.findFirst((at, state) -> true);
	}

	@Override
	public Optional<BlockPos> findFirst(BiPredicate<BlockPos, BlockState> predicate) {
		BlockPos[] found = {null};
		this.search(this.statePredicate, (at, state) -> {
			if (predicate.test(at, state)) {
				found[0] = at.immutable();
				return true;
			}
			return false;
		});
		return Optional.ofNullable(found[0]);
	}
}
