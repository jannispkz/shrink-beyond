package shrinkbeyond.mixin;

import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.play.Materials;

/** A chest or sign that was dug into does not drop as a whole one, however it breaks. */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class ShellsDropsMixin {
	@Inject(method = "getDrops", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$dropRemains(LootParams.Builder params, CallbackInfoReturnable<List<ItemStack>> info) {
		List<ItemStack> remains = Materials.remainsOf((BlockState) (Object) this, params.getOptionalParameter(LootContextParams.BLOCK_ENTITY));
		if (remains != null) {
			info.setReturnValue(remains);
		}
	}
}
