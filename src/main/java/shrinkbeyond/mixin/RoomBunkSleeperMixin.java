package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.interact.Bunks;

@Mixin(LivingEntity.class)
abstract class RoomBunkSleeperMixin {

	@Inject(method = "getBedOrientation", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$lieInBunk(CallbackInfoReturnable<Direction> info) {
		LivingEntity self = (LivingEntity) (Object) this;
		BlockPos pos = self.getSleepingPos().orElse(null);
		if (pos != null && Bunks.isBunk(self, pos)) {
			info.setReturnValue(Bunks.headTowards(self.level(), pos));
		}
	}
}
