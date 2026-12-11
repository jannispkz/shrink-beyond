package shrinkbeyond.depth;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.giant.Orbit;
import shrinkbeyond.size.TinySize;

/**
 * Pressing hard on the left side of your hip makes you smaller, the right side bigger. It only works once you are tiny,
 * so nobody can get stuck down there. The first step and the last one back take a mushroom, except in the End: nothing
 * grows there for someone tiny to eat, so the right hip takes them all the way back.
 * Giants press the same spots to switch between their sizes.
 */
public final class Hips {
	private Hips() {
	}

	public static void press(ServerPlayer player, boolean smaller) {
		boolean deep = Depth.of(player.level()) != null;
		if (Orbit.isIn(player.level())) {
			if (smaller) {
				Journey.smaller(player);
			}
		} else if (!deep && GiantSize.isGiant(player)) {
			GiantSize.press(player, smaller);
		} else if (!deep && !TinySize.isTiny(player)) {
			player.displayClientMessage(Component.translatable("message.shrinkbeyond." + (smaller ? "hip_needs_red" : "hip_needs_brown_first")), true);
		} else if (smaller) {
			Journey.smaller(player);
		} else if (!deep && !TinySize.isSpeck(player) && player.level().dimension() != Level.END) {
			player.displayClientMessage(Component.translatable("message.shrinkbeyond.hip_needs_brown"), true);
		} else if (!Journey.bigger(player)) {
			player.displayClientMessage(Component.translatable("message.shrinkbeyond.no_room"), true);
		}
	}
}
