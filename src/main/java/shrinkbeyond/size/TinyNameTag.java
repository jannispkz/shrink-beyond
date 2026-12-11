package shrinkbeyond.size;

/**
 * Where the name of a tiny player goes. The game draws names at one size, half a block over the head, which is far above
 * someone tiny. So the gap goes with the size of who wears the name, and the letters with the size of who reads it.
 */
public final class TinyNameTag {
	/** How high above the head the game draws a name, and how much of that the letters take up. */
	public static final double ABOVE_HEAD = 0.5;
	public static final double LETTERS = 0.225;

	private TinyNameTag() {
	}

	/** The height to draw the top of the letters at, above the feet. */
	public static double height(double head, double wearer, double reader) {
		return head + (ABOVE_HEAD - LETTERS) * wearer + LETTERS * reader;
	}
}
