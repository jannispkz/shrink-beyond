package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.play.LittleBeds;

@Mixin(LivingEntity.class)
abstract class LittleBedSleeperMixin {
	/** A bed puts its sleeper in the middle of the block, which is not where a little one is. */
	@Inject(method = "setPosToBed", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$stayOnTheLittleBed(BlockPos pos, CallbackInfo info) {
		if (LittleBeds.hasBed(((LivingEntity) (Object) this).level(), pos)) {
			info.cancel();
		}
	}

	@Inject(method = "getBedOrientation", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$lieAlongTheLittleBed(CallbackInfoReturnable<Direction> info) {
		LivingEntity self = (LivingEntity) (Object) this;
		BlockPos pos = self.getSleepingPos().orElse(null);
		Direction way = pos == null ? null : LittleBeds.headTowards(self, pos);
		if (way != null) {
			info.setReturnValue(way);
		}
	}

	/** Also when something wakes them, which does not tell anyone. */
	@Inject(method = "stopSleeping", at = @At("HEAD"))
	private void shrinkbeyond$freeTheLittleBed(CallbackInfo info) {
		LivingEntity self = (LivingEntity) (Object) this;
		BlockPos pos = self.level().isClientSide ? null : self.getSleepingPos().orElse(null);
		if (pos != null) {
			LittleBeds.leave(self, pos);
		}
	}
}
