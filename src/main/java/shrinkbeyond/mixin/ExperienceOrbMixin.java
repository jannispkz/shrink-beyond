package shrinkbeyond.mixin;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.size.TinySize;

/** Experience flies to a tiny player the way it flies to a normal one, with everything about it made tiny. */
@Mixin(ExperienceOrb.class)
abstract class ExperienceOrbMixin {
	@Shadow
	private Player followingPlayer;

	@Unique
	private double shrinkbeyond$scale() {
		return this.followingPlayer == null ? 1.0 : TinySize.scaleOf(this.followingPlayer);
	}

	/** The nearest of those it is close enough to for their size. */
	@Redirect(
		method = "scanForEntities",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getNearestPlayer(Lnet/minecraft/world/entity/Entity;D)Lnet/minecraft/world/entity/player/Player;")
	)
	private Player shrinkbeyond$noticeWhoIsNear(Level level, Entity orb, double reach) {
		return level.getNearestPlayer(
			orb.getX(), orb.getY(), orb.getZ(), reach,
			found -> !found.isSpectator() && found.distanceToSqr(orb) < Mth.square(reach * TinySize.scaleOf(found))
		);
	}

	@ModifyConstant(method = {"tick", "scanForEntities"}, constant = @Constant(doubleValue = 64.0))
	private double shrinkbeyond$reachSquared(double reach) {
		return reach * Mth.square(this.shrinkbeyond$scale());
	}

	/** How far it is pulled from, and how hard. */
	@ModifyConstant(method = "tick", constant = {@Constant(doubleValue = 8.0), @Constant(doubleValue = 0.1)})
	private double shrinkbeyond$pull(double value) {
		return value * this.shrinkbeyond$scale();
	}

	@Inject(method = "getDefaultGravity", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$fallSlower(CallbackInfoReturnable<Double> info) {
		info.setReturnValue(info.getReturnValue() * this.shrinkbeyond$scale());
	}
}
