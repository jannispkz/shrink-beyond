package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.golem.IronGolem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import shrinkbeyond.size.TinySize;

@Mixin(IronGolem.class)
abstract class LittleIronGolemMixin {
	/** A little iron golem tosses what it hits as high as is right for its size. */
	@ModifyConstant(method = "doHurtTarget", constant = @Constant(doubleValue = 0.4F))
	private double shrinkbeyond$toss(double up) {
		return up * TinySize.scaleOf((Entity) (Object) this);
	}
}
