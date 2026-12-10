package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.interact.Fixtures;

/** A button without its knob cannot be pressed. */
@Mixin(ButtonBlock.class)
abstract class FixtureButtonMixin {
	@Inject(method = "useWithoutItem", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$nothingToPress(
		BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> info
	) {
		if (Fixtures.isDead(level, pos, state)) {
			info.setReturnValue(InteractionResult.PASS);
		}
	}

	@Inject(method = "press", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$stuck(BlockState state, Level level, BlockPos pos, Player player, CallbackInfo info) {
		if (Fixtures.isDead(level, pos, state)) {
			info.cancel();
		}
	}

	/** Not by arrows either. One that is still in comes out as usual. */
	@Inject(method = "checkPressed", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$arrowsMiss(BlockState state, Level level, BlockPos pos, CallbackInfo info) {
		if (!state.getValue(ButtonBlock.POWERED) && Fixtures.isDead(level, pos, state)) {
			info.cancel();
		}
	}
}
