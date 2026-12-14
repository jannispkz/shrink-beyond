package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.pixel.TinyWater;
import shrinkbeyond.size.TinyMovement;
import shrinkbeyond.size.TinySize;

@Mixin(Player.class)
abstract class PlayerMixin {
	/** Dropped things leave just under the eyes, which for someone tiny is much less than for someone big. */
	@ModifyConstant(method = "drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;", constant = @Constant(doubleValue = 0.3F))
	private double shrinkbeyond$dropFromTheHand(double below) {
		return below * TinySize.scaleOf((Player) (Object) this);
	}

	/** The game picks up anything within a block of you, which is far for someone tiny. */
	@Redirect(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;inflate(DDD)Lnet/minecraft/world/phys/AABB;"))
	private AABB shrinkbeyond$reachForYourSize(AABB body, double x, double y, double z) {
		double scale = TinySize.scaleOf((Player) (Object) this);
		return body.inflate(x * scale, y * scale, z * scale);
	}

	/** On a horse you pick up what lies around its feet. On a friend's shoulder you do not reach down there. */
	@Redirect(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;minmax(Lnet/minecraft/world/phys/AABB;)Lnet/minecraft/world/phys/AABB;"))
	private AABB shrinkbeyond$reachFromTheShoulder(AABB body, AABB mount) {
		return ((Player) (Object) this).getRootVehicle() instanceof Player ? body : body.minmax(mount);
	}

	/** The view bobs less the slower you walk, and tiny players are always slow. */
	@Redirect(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;horizontalDistance()D"))
	private double shrinkbeyond$bobLikeNormal(Vec3 movement) {
		return movement.horizontalDistance() / TinyMovement.stride((Player) (Object) this);
	}

	/**
	 * Running water takes someone tiny along. The game drops very small speeds, so a pull from standing still has to be
	 * just above what it keeps.
	 */
	@Inject(method = "travel", at = @At("HEAD"))
	private void shrinkbeyond$current(Vec3 input, CallbackInfo info) {
		Player self = (Player) (Object) this;
		if (!TinySize.isTiny(self) || self.getAbilities().flying || self.isPassenger() || !self.isInWater()) {
			return;
		}
		Vec3 pull = TinyWater.current(self.level(), self.getBoundingBox().deflate(0.001 * TinySize.TINY_SCALE));
		if (pull != Vec3.ZERO) {
			Vec3 movement = self.getDeltaMovement();
			self.setDeltaMovement(carried(movement.x, pull.x), movement.y + pull.y * 0.014 * TinySize.TINY_SCALE, carried(movement.z, pull.z));
		}
	}

	@Unique
	private static double carried(double speed, double pull) {
		return Math.abs(pull) > 0.1 && Math.abs(speed) < 0.003 ? Math.signum(pull) * 0.0035 : speed + pull * 0.014 * TinySize.TINY_SCALE;
	}

	/** Whether there is water to swim up into, which may be drops of it. */
	@Redirect(method = "travel", at = @At(
		value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
	))
	private BlockState shrinkbeyond$dropsAbove(Level level, BlockPos pos) {
		Player self = (Player) (Object) this;
		boolean drops = TinySize.isTiny(self) && TinyWater.covers(level, self.position().add(0.0, 0.9 * TinySize.scaleOf(self), 0.0));
		return drops ? Blocks.WATER.defaultBlockState() : level.getBlockState(pos);
	}

	/** Swimming up and down where you look. */
	@ModifyVariable(method = "travel", at = @At(value = "LOAD", ordinal = 2), ordinal = 0)
	private double shrinkbeyond$diveSlower(double upwards) {
		return upwards * TinySize.scaleOf((Player) (Object) this);
	}

	/** How much water there has to be above someone to swim up into it. */
	@ModifyConstant(method = "travel", constant = {@Constant(doubleValue = 1.0), @Constant(doubleValue = 0.1)})
	private double shrinkbeyond$swimToTheTop(double height) {
		return height * TinySize.scaleOf((Player) (Object) this);
	}
}
