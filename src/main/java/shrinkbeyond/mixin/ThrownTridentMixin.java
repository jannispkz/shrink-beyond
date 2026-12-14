package shrinkbeyond.mixin;

import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import shrinkbeyond.little.LittleTrident;
import shrinkbeyond.size.TinySize;

@Mixin(ThrownTrident.class)
abstract class ThrownTridentMixin {
	/** With Loyalty a little one comes back at its own pace, not as a streak too fast to see. */
	@ModifyConstant(method = "tick", constant = @Constant(doubleValue = 0.05))
	private double shrinkbeyond$comeBackAtItsSize(double pull) {
		return (Object) this instanceof LittleTrident ? pull * TinySize.TINY_SCALE : pull;
	}
}
