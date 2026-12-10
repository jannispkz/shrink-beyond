package shrinkbeyond.mixin;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DetectorRailBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.interact.Fixtures;

/** A detector rail without redstone notices no carts. */
@Mixin(DetectorRailBlock.class)
abstract class FixtureDetectorRailMixin {
	@Inject(method = "getInteractingMinecartOfType", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$noticeNothing(
		Level level, BlockPos pos, Class<?> type, Predicate<Entity> filter, CallbackInfoReturnable<List<?>> info
	) {
		if (Fixtures.isDead(level, pos, level.getBlockState(pos))) {
			info.setReturnValue(List.of());
		}
	}
}
