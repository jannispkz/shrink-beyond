package shrinkbeyond.client;

import net.minecraft.client.gui.screens.inventory.SmithingScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.ItemStack;
import shrinkbeyond.play.TinyItem;

/** The smithing screen, with tiny armour put on the stand in it like normal armour. */
final class TinySmithingScreen extends SmithingScreen {
	TinySmithingScreen(SmithingMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
	}

	@Override
	public void slotChanged(AbstractContainerMenu menu, int slot, ItemStack stack) {
		super.slotChanged(menu, slot, TinyItem.grow(stack));
	}
}
