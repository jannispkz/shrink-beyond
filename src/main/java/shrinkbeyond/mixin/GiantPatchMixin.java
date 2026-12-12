package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.giant.GiantPatch;

/**
 * What a giant uses on a block, once the block itself had nothing to say about it. The call in here that does so is one
 * that other mods replace, so this only tells {@link GiantPatchUseMixin} which item it is about.
 */
@Mixin(ServerPlayerGameMode.class)
abstract class GiantPatchMixin {
	@Inject(method = "useItemOn", at = @At("HEAD"))
	private void shrinkbeyond$expectAPatch(
		ServerPlayer player, Level level, ItemStack stack, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> info
	) {
		GiantPatch.expect(stack);
	}

	@Inject(method = "useItemOn", at = @At("RETURN"))
	private void shrinkbeyond$expectNoPatch(
		ServerPlayer player, Level level, ItemStack stack, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> info
	) {
		GiantPatch.expect(null);
	}
}
