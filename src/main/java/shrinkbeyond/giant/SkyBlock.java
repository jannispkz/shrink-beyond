package shrinkbeyond.giant;

import net.minecraft.world.level.block.Block;

/** What the sun and the moon are made of in someone's hand. Neither can be put down for good. */
public class SkyBlock extends Block {
	private static final int SUN_RADIUS = 48;
	private static final int MOON_RADIUS = 28;

	public SkyBlock(Properties properties) {
		super(properties);
	}

	/** How many blocks from its middle the sun or the moon reaches. */
	public static int radius(boolean sun) {
		return sun ? SUN_RADIUS : MOON_RADIUS;
	}
}
