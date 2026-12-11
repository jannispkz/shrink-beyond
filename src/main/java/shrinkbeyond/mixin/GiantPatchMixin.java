package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.giant.GiantPatch;

/** What a giant uses on a block, once the block itself had nothing to say about it. */
@Mixin(ServerPlayerGameMode.class)
abstract class GiantPatchMixin {
	@Redirect(
		method = "useItemOn",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;")
	)
	private InteractionResult shrinkbeyond$workAPatch(ItemStack stack, UseOnContext context) {
		return GiantPatch.use(stack, context);
	}
}
