package shrinkbeyond.mixin;

import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.circuit.Circuits;

/**
 * A little piston breaks a shulker box in the hidden world. The one out here falls with what is in it, so the copy
 * drops nothing.
 */
@Mixin(ShulkerBoxBlock.class)
abstract class LittleShulkerDropMixin {
	@Inject(method = "getDrops", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$onlyTheRealOne(BlockState state, LootParams.Builder params, CallbackInfoReturnable<List<ItemStack>> info) {
		if (Circuits.isHidden(params.getLevel())) {
			info.setReturnValue(List.of());
		}
	}
}
