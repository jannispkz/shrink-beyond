package shrinkbeyond.play;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import shrinkbeyond.pixel.Pixel;

/**
 * One dig or placement, with everything needed to take it back.
 *
 * @param before what each changed pixel was
 * @param after what it became
 * @param gained the items that came out of it
 * @param parts how much it changed what they have coming of items that are not whole yet
 * @param spent the items it took
 * @param details what was written on the little blocks that went, and how they were named and set
 */
record PixelEdit(
	ResourceKey<Level> dimension, Map<BlockPos, Pixel> before, Map<BlockPos, Pixel> after, List<ItemStack> gained, Map<Item, Long> parts, List<ItemStack> spent,
	Map<BlockPos, LittleDetails> details
) {
}
