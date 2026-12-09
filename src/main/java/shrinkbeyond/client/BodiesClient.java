package shrinkbeyond.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import shrinkbeyond.interact.Webs;

/** Wriggling out of a cobweb. Only your own game knows which keys you are pressing. */
public final class BodiesClient {
	/** How long you have to keep struggling to get out on your own. */
	private static final int WRIGGLE_TICKS = 300;

	private static int effort;

	private BodiesClient() {
	}

	public static void register() {
		MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent.Post event) -> tick(Minecraft.getInstance()));
	}

	/** A friend, or the server, says you are loose. */
	public static void freed(int ticks) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null) {
			Webs.loosen(player, ticks);
		}
	}

	private static void tick(Minecraft client) {
		LocalPlayer player = client.player;
		if (client.isPaused()) {
			return;
		}
		if (player == null || !Webs.isStuck(player)) {
			effort = 0;
			return;
		}
		boolean struggling = player.input.jumping || player.input.forwardImpulse != 0.0F || player.input.leftImpulse != 0.0F;
		if (struggling && ++effort % 20 == 0) {
			player.playSound(SoundEvents.COBWEB_HIT, 0.6F, 1.5F);
		}
		player.displayClientMessage(
			Component.translatableWithFallback("message.shrinkbeyond.web", "Stuck in the web. Keep moving to wriggle out (%s%%)", effort * 100 / WRIGGLE_TICKS), true
		);
		if (effort >= WRIGGLE_TICKS) {
			effort = 0;
			Webs.loosen(player, Webs.FREE_TICKS);
			Webs.sendWriggled();
		}
	}
}
