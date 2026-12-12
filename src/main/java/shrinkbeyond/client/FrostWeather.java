package shrinkbeyond.client;

import org.jetbrains.annotations.Nullable;

/** Whether the weather is being drawn right now while everything is frozen. Then every biome has snow, for the one who draws. */
public final class FrostWeather {
	@Nullable
	private static Thread drawing;

	private FrostWeather() {
	}

	public static void draw(boolean frozen) {
		drawing = frozen ? Thread.currentThread() : null;
	}

	public static boolean isHere() {
		// In a world of your own, the server asks about the weather at the same time.
		return drawing != null && drawing == Thread.currentThread();
	}
}
