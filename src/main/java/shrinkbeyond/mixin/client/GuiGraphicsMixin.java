package shrinkbeyond.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** While tiny, a normal sized item is the odd one out, so it gets a mark in the corner of its slot. */
@Mixin(GuiGraphics.class)
public class GuiGraphicsMixin {
	/** A tiny pearl or wind charge shows the wait before the next one. */
	@Redirect(
		method = "renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getItem()Lnet/minecraft/world/item/Item;")
	)
	private Item shrinkbeyond$showTheWait(ItemStack stack) {
		return TinyItem.grow(stack).getItem();
	}

	@Inject(method = "renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V", at = @At("TAIL"))
	private void shrinkbeyond$markNormalItems(Font font, ItemStack stack, int x, int y, String text, CallbackInfo info) {
		Minecraft minecraft = Minecraft.getInstance();
		// The creative list is nothing but normal items, so marking them there says nothing.
		if (stack.isEmpty() || TinyItem.isTiny(stack) || minecraft.player == null || !TinySize.usesTinyThings(minecraft.player) || minecraft.screen instanceof CreativeModeInventoryScreen) {
			return;
		}
		GuiGraphics graphics = (GuiGraphics) (Object) this;
		for (int row = 0; row < 5; row++) {
			graphics.fill(RenderType.guiOverlay(), x, y + row, x + 5 - row, y + row + 1, 0xFF000000);
			if (row < 4) {
				graphics.fill(RenderType.guiOverlay(), x, y + row, x + 4 - row, y + row + 1, 0xFFFFD83D);
			}
		}
	}
}
