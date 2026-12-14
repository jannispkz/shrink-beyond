package shrinkbeyond.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import shrinkbeyond.net.Network;

/** Pressing your hip takes a moment, and the view closes in on it meanwhile. */
public final class HipKeys {
	private static final int PRESS_TICKS = 15;

	public static final KeyMapping LEFT = ShrinkBeyondClient.key("left_hip", InputConstants.KEY_COMMA);
	public static final KeyMapping RIGHT = ShrinkBeyondClient.key("right_hip", InputConstants.KEY_PERIOD);

	/** How long the server may take to make someone smaller. */
	private static final int LONGEST_WAIT = 40;

	private static int pressed;
	/** Ticks until the gaps between pixels close again when nothing happens. */
	private static int waiting;
	private static float gap;
	private static float oldGap;

	private HipKeys() {
	}

	public static void tick(Minecraft client) {
		boolean left = LEFT.isDown();
		if (client.player == null || client.gui.screen() != null || left == RIGHT.isDown()) {
			pressed = 0;
		} else if (++pressed == 1) {
			Network.sendToServer(new Network.Press(left));
		} else if (pressed == PRESS_TICKS) {
			Network.sendToServer(new Network.Hip(left));
			waiting = left ? LONGEST_WAIT : 0;
		}
		waiting--;
		oldGap = gap;
		gap = Mth.approach(gap, waiting > 0 || left && pressed > 0 ? 1.0F : 0.0F, 1.0F / PRESS_TICKS);
	}

	/** How much wider the gaps between pixels are than usual, because the player is about to fit in there. */
	static float gapWidth() {
		return Mth.lerp(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true), oldGap, gap);
	}

	public static void zoom(ComputeFovModifierEvent event) {
		float strength = Math.clamp((float) pressed / PRESS_TICKS, 0.0F, 1.0F);
		if (strength > 0.0F && pressed < PRESS_TICKS * 2) {
			event.setNewFovModifier(event.getNewFovModifier() * (1.0F - 0.35F * strength));
		}
	}
}
