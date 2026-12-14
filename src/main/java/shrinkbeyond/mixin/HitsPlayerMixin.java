package shrinkbeyond.mixin;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.play.Hits;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

@Mixin(Player.class)
abstract class HitsPlayerMixin {
	@Unique
	private boolean shrinkbeyond$measuring;
	@Unique
	private double shrinkbeyond$fell;
	@Unique
	private double shrinkbeyond$fellForTheirSize;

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
			this.shrinkbeyond$fellForTheirSize = self.fallDistance / size;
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
	@ModifyConstant(method = "doSweepAttack", constant = @Constant(doubleValue = 9.0))
	private double shrinkbeyond$sweepAsFarAsTheyAre(double reach) {
		double scale = TinySize.scaleOf((Player) (Object) this);
		return reach * scale * scale;
	}

	/** The swoosh of a sweep is as close as the sweep. */
	@Redirect(method = "doSweepAttack", at = @At(
		value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;sendParticles(Lnet/minecraft/core/particles/ParticleOptions;DDDIDDDD)I"
	))
	private int shrinkbeyond$smallSwoosh(
		ServerLevel level, ParticleOptions swoosh, double x, double y, double z, int count, double aheadX, double aheadY, double aheadZ, double speed
	) {
		double back = 1.0 - TinySize.scaleOf((Player) (Object) this);
		return level.sendParticles(swoosh, x - aheadX * back, y, z - aheadZ * back, count, aheadX, aheadY, aheadZ, speed);
	}

	/** A tiny axe knocks a tiny shield aside, and does nothing to a big one. */
	@Redirect(method = "blockUsingItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getSecondsToDisableBlocking()F"))
	private float shrinkbeyond$bigShieldsHold(LivingEntity attacker) {
		ItemStack shield = ((Player) (Object) this).getItemBlockingWith();
		boolean tooBig = TinyItem.isTiny(attacker.getActiveItem()) && shield != null && !TinyItem.isTiny(shield);
		return tooBig ? 0.0F : attacker.getSecondsToDisableBlocking();
	}
}
