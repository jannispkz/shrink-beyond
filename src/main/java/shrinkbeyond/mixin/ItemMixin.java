package shrinkbeyond.mixin;

import net.minecraft.core.component.DataComponentMap;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.size.Mushrooms;

@Mixin(Item.class)
abstract class ItemMixin {
	@Unique
	private DataComponentMap shrinkbeyond$food;

	/**
	 * Mushrooms are food. Forge's event for this is lost when the game starts straight into a world, because the
	 * recipes are read before Forge starts delivering events and the item keeps what it had then.
	 */
	@Inject(method = "components", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$mushroomsAreFood(CallbackInfoReturnable<DataComponentMap> cir) {
		if ((Object) this instanceof BlockItem item && (item.getBlock() == Blocks.RED_MUSHROOM || item.getBlock() == Blocks.BROWN_MUSHROOM)) {
			if (shrinkbeyond$food == null) {
				shrinkbeyond$food = Mushrooms.asFood(cir.getReturnValue());
			}
			cir.setReturnValue(shrinkbeyond$food);
		}
	}
}
