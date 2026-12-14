package shrinkbeyond.config;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.depth.Journey;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.giant.Orbit;
import shrinkbeyond.size.TinySize;

/** Keeps everybody within the sizes there are on this server. Asked on both sides, where the player's own game only knows the size they have right now. */
public final class Limits {
	private static final int TICKS = 20;

	private Limits() {
	}

	/** Whether there is a size below theirs for this player to go to. */
	public static boolean canShrink(Player player) {
		if (Orbit.isIn(player.level()) || GiantSize.isGiant(player)) {
			return true;
		}
		double scale = TinySize.scaleAfterChanging(player);
		boolean last = Depth.of(player.level()) != null || scale < TinySize.TINY_SCALE * 0.99;
		return !Settings.of(player.level()).isTooSmall(last ? 0.0 : scale < 0.99 ? TinySize.SPECK_SCALE : TinySize.TINY_SCALE);
	}

	/** Whether there is a size above theirs for this player to go to. Back up to normal there always is. */
	public static boolean canGrow(Player player) {
		return TinySize.isTiny(player) || Depth.of(player.level()) != null || !Settings.of(player.level()).isTooBig(GiantSize.sizeAfter(player));
	}

	/** Takes whoever is past a limit one step back towards it, the way they would go themselves. */
	public static void tick(ServerPlayer player) {
		Settings settings = Settings.ofServer();
		if (settings.biggest() == Settings.NO_LIMIT && settings.smallest() == 0.0 || (player.tickCount + player.getId()) % TICKS != 0) {
			return;
		}
		keep(player);
	}

	public static void keep(ServerPlayer player) {
		Settings settings = Settings.ofServer();
		if (player.isSpectator() || Journey.isBusy(player) || GiantSize.isChanging(player)) {
			return;
		}
		if (Orbit.isIn(player.level())) {
			if (settings.isTooBig(Settings.NO_LIMIT)) {
				Orbit.leave(player);
			}
		} else if (GiantSize.isGiant(player)) {
			if (settings.isTooBig(GiantSize.scaleOf(player))) {
				GiantSize.shrink(player);
			}
		} else if (Depth.of(player.level()) != null) {
			if (settings.isTooSmall(0.0)) {
				Journey.comeBack(player);
			}
		} else if (TinySize.isTiny(player) && settings.isTooSmall(TinySize.scaleOf(player))
			// Never through what is around them: that can be their home. Then it waits until they step outside.
			&& TinySize.findRoomToGrow(player, TinySize.sizeAfter(player)).isPresent()) {
			TinySize.grow(player);
		}
	}
}
