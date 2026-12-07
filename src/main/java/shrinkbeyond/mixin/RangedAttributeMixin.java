package shrinkbeyond.mixin;

import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import shrinkbeyond.size.TinySize;

@Mixin(RangedAttribute.class)
abstract class RangedAttributeMixin implements TinySize.SmallestValue {
	@Shadow
	@Final
	@Mutable
	private double minValue;

	@Override
	public void shrinkbeyond$setMinValue(double value) {
		this.minValue = value;
	}
}
