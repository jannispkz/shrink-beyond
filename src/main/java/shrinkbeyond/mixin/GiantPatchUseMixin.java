package shrinkbeyond.mixin;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.giant.GiantPatch;

/** The other half of {@link GiantPatchMixin}. */
@Mixin(ItemStack.class)
abstract class GiantPatchUseMixin {
	@Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$workAPatch(UseOnContext context, CallbackInfoReturnable<InteractionResult> info) {
		ItemStack stack = (ItemStack) (Object) this;
		if (!context.getLevel().isClientSide() && GiantPatch.isExpected(stack)) {
			info.setReturnValue(GiantPatch.use(stack, context));
		}
	}
}
