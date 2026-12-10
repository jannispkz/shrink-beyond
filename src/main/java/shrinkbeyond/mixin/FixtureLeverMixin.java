package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.interact.Fixtures;

/** A lever without a handle stays the way it is. */
@Mixin(LeverBlock.class)
abstract class FixtureLeverMixin {
	@Inject(method = "useWithoutItem", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$nothingToPull(
		BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> info
	) {
		if (Fixtures.isDead(level, pos, state)) {
			info.setReturnValue(InteractionResult.PASS);
		}
	}

	/** Also not by a wind charge. */
	@Inject(method = "pull", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$stuck(BlockState state, Level level, BlockPos pos, Player player, CallbackInfo info) {
		if (Fixtures.isDead(level, pos, state)) {
			info.cancel();
		}
	}
}
