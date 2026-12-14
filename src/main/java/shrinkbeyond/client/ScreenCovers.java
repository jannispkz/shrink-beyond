package shrinkbeyond.client;

import java.util.function.Predicate;
import net.minecraftforge.client.event.RenderBlockScreenEffectEvent;
import net.minecraftforge.client.event.RenderBlockScreenEffectEvent.BlockOverlayEvent;
import net.minecraftforge.client.event.RenderBlockScreenEffectEvent.WaterOverlayEvent;

/** Takes away what covers the whole screen inside a block or under water. */
final class ScreenCovers {
	private ScreenCovers() {
	}

	static void hideBlock(Predicate<BlockOverlayEvent> when) {
		BlockOverlayEvent.BUS.addListener((Predicate<BlockOverlayEvent>) event -> when.test(event) && hide(event));
	}

	static void hideWater(Predicate<WaterOverlayEvent> when) {
		WaterOverlayEvent.BUS.addListener((Predicate<WaterOverlayEvent>) event -> when.test(event) && hide(event));
	}

	/** Forge draws the usual cover after all for a cancelled event that brings nothing to draw in its place. */
	private static boolean hide(RenderBlockScreenEffectEvent event) {
		event.setCustomRenderer((pose, collector) -> {
		});
		return true;
	}
}
