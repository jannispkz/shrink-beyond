package shrinkbeyond.config;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.Level;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.size.TinySize;

/**
 * What the owner of the server has decided, see {@link ServerConfig}. The players' own games are told, because they work
 * out a lot by themselves: what someone bumps into, and whether a bite does anything.
 *
 * @param biggest how many times as big as normal anyone can get, or {@link #NO_LIMIT}
 * @param smallest how small anyone can get, 1 for nobody at all and 0 for no limit
 * @param littleHomes out of a hundred little homes, how many are built
 */
public record Settings(
	double biggest, double smallest, boolean burstOut, boolean breakBlocks, Victims hurtOthers, int blocksPerTick,
	boolean fitThroughGaps, boolean pickUpPlayers, int littleHomes
) {
	public static final double NO_LIMIT = Double.POSITIVE_INFINITY;
	public static final Settings DEFAULT = new Settings(NO_LIMIT, 0.0, true, true, Victims.EVERYONE, 3000, true, true, 100);

	public static final StreamCodec<RegistryFriendlyByteBuf, Settings> STREAM_CODEC = StreamCodec.of(
		(buffer, settings) -> {
			buffer.writeDouble(settings.biggest).writeDouble(settings.smallest);
			buffer.writeBoolean(settings.burstOut).writeBoolean(settings.breakBlocks);
			buffer.writeEnum(settings.hurtOthers).writeVarInt(settings.blocksPerTick);
			buffer.writeBoolean(settings.fitThroughGaps).writeBoolean(settings.pickUpPlayers);
			buffer.writeVarInt(settings.littleHomes);
		},
		buffer -> new Settings(
			buffer.readDouble(), buffer.readDouble(), buffer.readBoolean(), buffer.readBoolean(), buffer.readEnum(Victims.class), buffer.readVarInt(),
			buffer.readBoolean(), buffer.readBoolean(), buffer.readVarInt()
		)
	);

	/** Who giants hurt without aiming at them. */
	public enum Victims {
		EVERYONE, CREATURES, NOBODY
	}

	private static volatile Settings onServer = DEFAULT;
	private static volatile Settings onClient = DEFAULT;

	public static Settings of(Level level) {
		return level.isClientSide() ? onClient : onServer;
	}

	/** The ones of the server, for what has no world at hand. */
	public static Settings ofServer() {
		return onServer;
	}

	public static void setOnServer(Settings settings) {
		onServer = settings;
	}

	public static void setOnClient(Settings settings) {
		onClient = settings;
	}

	/** Whether growing to this size is too much here. The size after the last one counts as {@link #NO_LIMIT}. */
	public boolean isTooBig(double scale) {
		return scale > this.biggest * 1.01;
	}

	/** Whether this is smaller than anyone may be. Anything past {@link TinySize#SPECK_SCALE} counts as 0. */
	public boolean isTooSmall(double scale) {
		return scale < this.smallest * 0.99;
	}

	/** The names of the sizes in the file. */
	static double biggest(String name) {
		return switch (name) {
			case "normal" -> 1.0;
			case "4x" -> GiantSize.BIG;
			case "16x" -> GiantSize.HUGE;
			case "64x" -> GiantSize.COLOSSAL;
			default -> NO_LIMIT;
		};
	}

	static double smallest(String name) {
		return switch (name) {
			case "normal" -> 1.0;
			case "tiny" -> TinySize.TINY_SCALE;
			case "speck" -> TinySize.SPECK_SCALE;
			default -> 0.0;
		};
	}
}
