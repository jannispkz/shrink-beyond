package shrinkbeyond.giant;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.IntSupplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import shrinkbeyond.config.Settings;

/**
 * Digging that is too much for one tick, like a huge crater or a way through a mountain. It is done column by column, the
 * nearest first, and what does not fit follows in the next ticks, as with buildings coming down.
 */
final class Earthworks {
	/** Work is counted in blocks looked at, and taking one away is as much work as looking at this many. */
	static final int TAKEN = 16;

	private static final List<Earthworks> WAITING = new ArrayList<>();

	private final ServerPlayer giant;
	private final ServerLevel level;
	private final boolean plowing;
	private final ArrayDeque<IntSupplier> columns;
	/** What has to happen once it is over, finished or not. */
	private final Runnable end;

	private Earthworks(ServerPlayer giant, boolean plowing, List<IntSupplier> columns, Runnable end) {
		this.giant = giant;
		this.level = giant.serverLevel();
		this.plowing = plowing;
		this.columns = new ArrayDeque<>(columns);
		this.end = end;
	}

	/**
	 * Does as much as fits right away and leaves the rest for later.
	 *
	 * @param columns each digs its part and says how much work that was
	 */
	static void start(ServerPlayer giant, boolean plowing, List<IntSupplier> columns) {
		start(giant, plowing, columns, () -> {
		});
	}

	/** @param end runs when the last column is done, and also when the rest is called off */
	static void start(ServerPlayer giant, boolean plowing, List<IntSupplier> columns, Runnable end) {
		Earthworks works = new Earthworks(giant, plowing, columns, end);
		works.dig(perTick());
		if (works.columns.isEmpty()) {
			end.run();
		} else {
			WAITING.add(works);
		}
	}

	private static int perTick() {
		return Settings.ofServer().blocksPerTick() * TAKEN;
	}

	/** Whether the way this giant shoved through is still giving way. */
	static boolean isPlowing(ServerPlayer giant) {
		return WAITING.stream().anyMatch(works -> works.plowing && works.giant == giant);
	}

	static void tick() {
		int left = perTick();
		Iterator<Earthworks> waiting = WAITING.iterator();
		while (waiting.hasNext() && left > 0) {
			Earthworks works = waiting.next();
			// Gone, or the game rule has been switched off in the meantime.
			if (works.giant.hasDisconnected() || works.giant.serverLevel() != works.level || !Crushing.isAllowed(works.level)) {
				waiting.remove();
				works.end.run();
				continue;
			}
			left -= works.dig(left);
			if (works.columns.isEmpty()) {
				waiting.remove();
				works.end.run();
			}
		}
	}

	/** Before the world is saved: nothing more gets dug, but what already was is not lost. */
	static void finishAll() {
		WAITING.forEach(works -> works.end.run());
		WAITING.clear();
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
