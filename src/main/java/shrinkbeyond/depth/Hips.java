package shrinkbeyond.depth;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import shrinkbeyond.size.TinySize;

/**
 * Pressing hard on the left side of your hip makes you smaller, the right side bigger. It only works once you are tiny,
 * so nobody can get stuck down there. The first step and the last one back take a mushroom.
 */
public final class Hips {
	private Hips() {
	}

	public static void press(ServerPlayer player, boolean smaller) {
		boolean deep = Depth.of(player.level()) != null;
		if (!deep && !TinySize.isTiny(player)) {
			player.displayClientMessage(Component.translatable("message.shrinkbeyond.hip_needs_red"), true);
		} else if (smaller) {
			Journey.smaller(player);
		} else if (!deep && !TinySize.isSpeck(player)) {
			player.displayClientMessage(Component.translatable("message.shrinkbeyond.hip_needs_brown"), true);
		} else if (!Journey.bigger(player)) {
			player.displayClientMessage(Component.translatable("message.shrinkbeyond.no_room"), true);
		}
	}
}
