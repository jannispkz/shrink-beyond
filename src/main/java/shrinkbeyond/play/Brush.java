package shrinkbeyond.play;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.TieredItem;

/** How big a cube of pixels you work with at once: 1, 2, 4 or 8 wide. */
public final class Brush {
	public static final int BIGGEST = 8;

	private static final Map<UUID, Integer> ON_SERVER = new HashMap<>();
	private static int onClient = 1;

	private Brush() {
	}

	public static int of(Player player) {
		return player.level().isClientSide ? onClient : ON_SERVER.getOrDefault(player.getUUID(), 1);
	}

	public static void set(Player player, int size) {
		if (player.level().isClientSide) {
			onClient = size;
		} else if (size == 1 || size == 2 || size == 4 || size == BIGGEST) {
			ON_SERVER.put(player.getUUID(), size);
		}
	}

	/** Everyone starts with single pixels when they join. */
	public static void forget(Player player) {
		ON_SERVER.remove(player.getUUID());
	}

	public static void forgetOnClient() {
		onClient = 1;
	}

	public static int next(int size) {
		return size >= BIGGEST ? 1 : size * 2;
	}

	/** Better tools can dig bigger pieces. */
	public static int digLimit(Player player) {
		if (player.hasInfiniteMaterials()) {
			return BIGGEST;
		}
		if (!(TinyItem.grow(player.getMainHandItem()).getItem() instanceof TieredItem tiered)) {
			return 1;
		}
		float tier = tiered.getTier().getAttackDamageBonus();
		return tier >= 3.0F ? 8 : tier >= 2.0F ? 4 : 2;
	}

	public static int forDigging(Player player) {
		return Math.min(of(player), digLimit(player));
	}

	/**
	 * One pixel takes as long as a whole block does at normal size. Bigger pieces take longer, but always less time than
	 * digging the same pixels one by one.
	 */
	static float speed(int size) {
		return switch (size) {
			case 1 -> 1.0F;
			case 2 -> 0.625F;
			case 4 -> 0.375F;
			default -> 0.1875F;
		};
	}
}
