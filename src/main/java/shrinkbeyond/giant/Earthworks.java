package shrinkbeyond.giant;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.IntSupplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Digging that is too much for one tick, like a huge crater or a way through a mountain. It is done column by column, the
 * nearest first, and what does not fit follows in the next ticks, as with buildings coming down.
 */
final class Earthworks {
	/** Work is counted in blocks looked at, and taking one away is as much work as looking at this many. */
	static final int TAKEN = 16;
	private static final int PER_TICK = 3000 * TAKEN;

	private static final List<Earthworks> WAITING = new ArrayList<>();

	private final ServerPlayer giant;
	private final ServerLevel level;
	private final boolean plowing;
	private final ArrayDeque<IntSupplier> columns;

	private Earthworks(ServerPlayer giant, boolean plowing, List<IntSupplier> columns) {
		this.giant = giant;
		this.level = giant.serverLevel();
		this.plowing = plowing;
		this.columns = new ArrayDeque<>(columns);
	}

	/**
	 * Does as much as fits right away and leaves the rest for later.
	 *
	 * @param columns each digs its part and says how much work that was
	 */
	static void start(ServerPlayer giant, boolean plowing, List<IntSupplier> columns) {
		Earthworks works = new Earthworks(giant, plowing, columns);
		works.dig(PER_TICK);
		if (!works.columns.isEmpty()) {
			WAITING.add(works);
		}
	}

	/** Whether the way this giant shoved through is still giving way. */
	static boolean isPlowing(ServerPlayer giant) {
		return WAITING.stream().anyMatch(works -> works.plowing && works.giant == giant);
	}

	static void tick() {
		int left = PER_TICK;
		Iterator<Earthworks> waiting = WAITING.iterator();
		while (waiting.hasNext() && left > 0) {
			Earthworks works = waiting.next();
			// Gone, or the game rule has been switched off in the meantime.
			if (works.giant.hasDisconnected() || works.giant.serverLevel() != works.level || !Crushing.isAllowed(works.level)) {
				waiting.remove();
				continue;
			}
			left -= works.dig(left);
			if (works.columns.isEmpty()) {
				waiting.remove();
			}
		}
	}

	static void forgetAll() {
		WAITING.clear();
	}

	private int dig(int most) {
		int done = 0;
		while (done < most && !this.columns.isEmpty()) {
			done += this.columns.poll().getAsInt();
		}
		return done;
	}
}
