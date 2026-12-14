package shrinkbeyond.mixin;

import java.util.OptionalDouble;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.interact.Bunks;
import shrinkbeyond.play.LittleBeds;

@Mixin(LivingEntity.class)
abstract class LittleBedSleeperMixin {
	@Unique
	private boolean shrinkbeyond$hasTheirBed(BlockPos pos) {
		LivingEntity self = (LivingEntity) (Object) this;
		return LittleBeds.hasBed(self.level(), pos) || Bunks.isBunk(self, pos);
	}

	/** The game asks how high the bed is, and whatever does not say is no bed to lie down in. */
	@Redirect(method = "startSleeping", at = @At(
		value = "INVOKE",
		target = "Lnet/minecraft/world/level/block/state/BlockState;getBedHeight(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Ljava/util/OptionalDouble;"
	))
	private OptionalDouble shrinkbeyond$lieDown(BlockState state, Level level, BlockPos pos) {
		return this.shrinkbeyond$hasTheirBed(pos) ? OptionalDouble.of(0.0) : state.getBedHeight(level, pos);
	}

	/** A bed puts its sleeper in the middle of the block, which is not where a little one is, and solid wood in a bookshelf. */
	@Inject(method = "setPosToBed(DLnet/minecraft/core/BlockPos;)V", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$stayWhereTheyLie(double height, BlockPos pos, CallbackInfo info) {
		if (this.shrinkbeyond$hasTheirBed(pos)) {
			info.cancel();
		}
	}

	@Inject(method = "setPosToBed(Lnet/minecraft/core/BlockPos;)Z", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$stillInBed(BlockPos pos, CallbackInfoReturnable<Boolean> info) {
		if (this.shrinkbeyond$hasTheirBed(pos)) {
			info.setReturnValue(true);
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
		BlockPos pos = self.level().isClientSide() ? null : self.getSleepingPos().orElse(null);
		if (pos != null) {
			LittleBeds.leave(self, pos);
		}
	}
}
