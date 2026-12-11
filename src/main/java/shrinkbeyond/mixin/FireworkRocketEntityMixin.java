package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.little.LittleThrown;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

@Mixin(FireworkRocketEntity.class)
abstract class FireworkRocketEntityMixin {
	@Shadow
	private LivingEntity attachedToEntity;

	/** A rocket pushes a tiny glider as fast for their size as a big one. */
	@ModifyConstant(method = "tick", constant = {@Constant(doubleValue = 0.1), @Constant(doubleValue = 1.5)})
	private double shrinkbeyond$boostBySize(double speed) {
		return this.attachedToEntity == null ? speed : speed * TinySize.scaleOf(this.attachedToEntity);
	}

	/** A tiny rocket goes off tiny, or the big blast would come out of it. */
	@Inject(method = "explode", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$goOffSmall(CallbackInfo info) {
		FireworkRocketEntity self = (FireworkRocketEntity) (Object) this;
		if (TinyItem.isTiny(self.getItem()) && self.level() instanceof ServerLevel level) {
			LittleThrown.burst(level, self, TinyItem.grow(self.getItem()), self.getOwner());
			self.discard();
			info.cancel();
		}
	}
}
