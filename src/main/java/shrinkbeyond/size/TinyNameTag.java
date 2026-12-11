package shrinkbeyond.size;

/**
 * How big a name is and where it goes. The game draws every name at one size, half a block over the head, which is huge
 * over someone tiny. So a name is as big as whoever wears it, though never so small for whoever reads it that they could
 * not make it out up close.
 */
public final class TinyNameTag {
	/** How high above the head the game draws a name, and how much of that the letters take up. */
	public static final double ABOVE_HEAD = 0.5;
	public static final double LETTERS = 0.225;
	/** The smallest a name gets, next to the size of who reads it. */
	public static final double SMALLEST = 1.0 / 8.0;

	private TinyNameTag() {
	}

	/** How big the letters are, next to the game's own, for these two sizes. */
	public static double letters(double wearer, double reader) {
		return Math.max(wearer, reader * SMALLEST);
	}

	/** The height to draw the top of the letters at, above the feet. */
	public static double height(double head, double wearer, double letters) {
		return head + (ABOVE_HEAD - LETTERS) * wearer + LETTERS * letters;
	}
}
