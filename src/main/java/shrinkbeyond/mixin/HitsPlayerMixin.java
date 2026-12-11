package shrinkbeyond.mixin;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.play.Hits;
import shrinkbeyond.size.TinySize;

@Mixin(Player.class)
abstract class HitsPlayerMixin {
	@Unique
	private boolean shrinkbeyond$measuring;
	@Unique
	private float shrinkbeyond$fell;
	@Unique
	private float shrinkbeyond$fellForTheirSize;

	/**
	 * While they swing, a fall counts as long as it is next to them. A mace smashes after a drop of a block and a half
	 * for their size, so a giant's jump is no smash and a tiny one's drop off a few pixels is. The same goes for the
	 * damage of the smash and for Wind Burst.
	 */
	@Inject(method = "attack", at = @At("HEAD"))
	private void shrinkbeyond$fallForTheirSize(Entity target, CallbackInfo info) {
		Player self = (Player) (Object) this;
		double size = Hits.size(self);
		this.shrinkbeyond$measuring = size != 1.0;
		if (this.shrinkbeyond$measuring) {
			this.shrinkbeyond$fell = self.fallDistance;
			this.shrinkbeyond$fellForTheirSize = (float) (self.fallDistance / size);
			self.fallDistance = this.shrinkbeyond$fellForTheirSize;
		}
	}

	@Inject(method = "attack", at = @At("RETURN"))
	private void shrinkbeyond$fallAsItWas(Entity target, CallbackInfo info) {
		Player self = (Player) (Object) this;
		// A smash ends the fall, and then it stays ended.
		if (this.shrinkbeyond$measuring && self.fallDistance == this.shrinkbeyond$fellForTheirSize) {
			self.fallDistance = this.shrinkbeyond$fell;
		}
		this.shrinkbeyond$measuring = false;
	}

	/** A tiny sword sweeps as far as it is long. */
	@ModifyConstant(method = "attack", constant = @Constant(doubleValue = 9.0))
	private double shrinkbeyond$sweepAsFarAsTheyAre(double reach) {
		double scale = TinySize.scaleOf((Player) (Object) this);
		return reach * scale * scale;
	}

	/** The sweep pushes before it hurts, so nothing else knows yet how small the one doing it is. */
	@Redirect(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;knockback(DDD)V", ordinal = 1))
	private void shrinkbeyond$sweepGently(LivingEntity swept, double strength, double x, double z) {
		swept.knockback(strength * TinySize.force((Player) (Object) this, swept), x, z);
	}

	/** The swoosh of a sweep is as close as the sweep. */
	@Inject(method = "sweepAttack", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$smallSwoosh(CallbackInfo info) {
		Player self = (Player) (Object) this;
		if (!TinySize.isTiny(self)) {
			return;
		}
		double x = -Mth.sin(self.getYRot() * Mth.DEG_TO_RAD);
		double z = Mth.cos(self.getYRot() * Mth.DEG_TO_RAD);
		double scale = TinySize.scaleOf(self);
		if (self.level() instanceof ServerLevel level) {
			level.sendParticles(ParticleTypes.SWEEP_ATTACK, self.getX() + x * scale, self.getY(0.5), self.getZ() + z * scale, 0, x, 0.0, z, 0.0);
		}
		info.cancel();
	}
}
