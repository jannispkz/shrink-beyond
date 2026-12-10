package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.WeightedPressurePlateBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.interact.Fixtures;

/** A plate that is mostly gone feels nothing. */
@Mixin({PressurePlateBlock.class, WeightedPressurePlateBlock.class})
abstract class FixturePlateMixin {
	@Inject(method = "getSignalStrength", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$feelNothing(Level level, BlockPos pos, CallbackInfoReturnable<Integer> info) {
		if (Fixtures.isDead(level, pos, level.getBlockState(pos))) {
			info.setReturnValue(0);
		}
	}
}
