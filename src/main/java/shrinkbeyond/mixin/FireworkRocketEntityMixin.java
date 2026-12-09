package shrinkbeyond.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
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
}
