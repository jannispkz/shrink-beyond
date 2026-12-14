package shrinkbeyond.mixin;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.interact.Bunks;

/** Players and hoppers both put books in through here. */
@Mixin(ChiseledBookShelfBlockEntity.class)
abstract class RoomBunkBookMixin {
	@Inject(method = "setItem", at = @At("TAIL"))
	private void shrinkbeyond$pushOut(int slot, ItemStack stack, CallbackInfo info) {
		ChiseledBookShelfBlockEntity shelf = (ChiseledBookShelfBlockEntity) (Object) this;
		if (shelf.getLevel() != null && !shelf.getLevel().isClientSide() && !shelf.getItem(slot).isEmpty()) {
			Bunks.putOut(shelf.getLevel(), shelf.getBlockPos(), slot);
		}
	}
}
