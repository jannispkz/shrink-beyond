package shrinkbeyond.client;

import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import shrinkbeyond.depth.Trophies;

/** The imaginary cabinet where you award yourself a small keepsake for each hoop. */
public final class TrophyShelf {
	private static final ResourceLocation WOOD = ResourceLocation.withDefaultNamespace("textures/block/dark_oak_planks.png");
	private static final ResourceLocation BACK = ResourceLocation.withDefaultNamespace("textures/block/stripped_dark_oak_log.png");
	private static final int SLOT = 48;
	private static final int BOARD = 8;
	private static final long SLIDE = 700;
	private static final long DROP = 1200;
	private static final long SHOWN = 7000;

	private static int trophies;
	private static long shownAt = -SHOWN;

	private TrophyShelf() {
	}

	/** @param count how many trophies the player has won, including the new one */
	public static void show(int count) {
		trophies = count;
		shownAt = Util.getMillis();
	}

	static void draw(GuiGraphics graphics, DeltaTracker delta) {
		long time = Util.getMillis() - shownAt;
		if (time >= SHOWN) {
			return;
		}
		List<ItemStack> items = Trophies.shelf(trophies);
		float shown = Mth.clamp(Math.min(time, SHOWN - time) / (float) SLIDE, 0.0F, 1.0F);
		int width = items.size() * SLOT + BOARD * 2;
		int height = SLOT + BOARD * 2;
		int left = (graphics.guiWidth() - width) / 2;
		int top = graphics.guiHeight() / 2 - 20 + Math.round((1.0F - Mth.sin(shown * Mth.HALF_PI)) * graphics.guiHeight());

		graphics.blit(WOOD, left, top, 0.0F, 0.0F, width, height, 32, 32);
		graphics.setColor(0.5F, 0.5F, 0.5F, 1.0F);
		graphics.blit(BACK, left + BOARD, top + BOARD, 0.0F, 0.0F, width - BOARD * 2, SLOT, 32, 32);
		graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
		for (int i = 0; i < items.size(); i++) {
			boolean isNew = i == Trophies.newestSlot(trophies);
			if (isNew && time < DROP) {
				continue;
			}
			float fall = isNew ? 1.0F - Mth.clamp((time - DROP) / 350.0F, 0.0F, 1.0F) : 0.0F;
			graphics.pose().pushPose();
			graphics.pose().translate(left + BOARD + i * SLOT, top + BOARD - fall * fall * 70.0F, 100.0F);
			graphics.pose().scale(3.0F, 3.0F, 1.0F);
			graphics.renderItem(items.get(i), 0, 0);
			graphics.pose().popPose();
		}
		if (time > DROP) {
			Component text = Component.translatable(trophies % 2 == 1 ? "message.shrinkbeyond.well_done" : "message.shrinkbeyond.well_done_indeed");
			graphics.drawCenteredString(Minecraft.getInstance().font, text, graphics.guiWidth() / 2, top - 14, 0xFFE9A0);
		}
	}
}
