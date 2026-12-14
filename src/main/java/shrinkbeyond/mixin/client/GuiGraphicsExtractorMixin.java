package shrinkbeyond.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** While tiny, a normal sized item is the odd one out, so it gets a mark in the corner of its slot. */
@Mixin(GuiGraphicsExtractor.class)
abstract class GuiGraphicsExtractorMixin {
	@Inject(method = "itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V", at = @At("TAIL"))
	private void shrinkbeyond$markNormalItems(Font font, ItemStack stack, int x, int y, String text, CallbackInfo info) {
		Minecraft client = Minecraft.getInstance();
		// The creative list is nothing but normal items, so marking them there says nothing.
		if (stack.isEmpty() || TinyItem.isTiny(stack) || client.player == null || !TinySize.usesTinyThings(client.player)
			|| client.gui.screen() instanceof CreativeModeInventoryScreen) {
			return;
		}
		GuiGraphicsExtractor graphics = (GuiGraphicsExtractor) (Object) this;
		for (int row = 0; row < 5; row++) {
			graphics.fill(x, y + row, x + 5 - row, y + row + 1, 0xFF000000);
			if (row < 4) {
				graphics.fill(x, y + row, x + 4 - row, y + row + 1, 0xFFFFD83D);
			}
		}
	}
}
