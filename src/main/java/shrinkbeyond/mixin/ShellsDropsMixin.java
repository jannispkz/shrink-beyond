package shrinkbeyond.mixin;

import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.play.DugBlock;

/** A chest or sign that was dug into keeps its holes, however it breaks. */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class ShellsDropsMixin {
	@Inject(method = "getDrops", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$dropRemains(LootParams.Builder params, CallbackInfoReturnable<List<ItemStack>> info) {
		List<ItemStack> remains = DugBlock.remainsOf((BlockState) (Object) this, params);
		if (remains != null) {
			info.setReturnValue(remains);
		}
	}
}
