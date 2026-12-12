package shrinkbeyond.play;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.minecraft.world.item.SpawnEggItem;

/** What the creative tab of tiny things shows: everything the tabs before it do, only tiny. */
public final class TinyTab {
	private TinyTab() {
	}

	public static void fill(CreativeModeTab.ItemDisplayParameters parameters, CreativeModeTab.Output output) {
		var seen = ItemStackLinkedSet.createTypeAndComponentsSet();
		// The game fills the tabs in the order they were registered, so the ones before this are full by now.
		BuiltInRegistries.CREATIVE_MODE_TAB.stream()
			.filter(tab -> tab.getType() == CreativeModeTab.Type.CATEGORY)
			.forEach(tab -> tab.getSearchTabDisplayItems().forEach(stack -> {
				// Nothing comes out of a tiny spawn egg.
				if (!TinyItem.isTiny(stack) && !(stack.getItem() instanceof DugBlock) && !(stack.getItem() instanceof SpawnEggItem)) {
					seen.add(TinyItem.shrink(stack.copyWithCount(1)));
				}
			}));
		seen.forEach(output::accept);
	}
}
