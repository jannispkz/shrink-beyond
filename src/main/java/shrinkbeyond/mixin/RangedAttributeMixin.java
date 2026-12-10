package shrinkbeyond.mixin;

import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.size.TinySize;

@Mixin(RangedAttribute.class)
abstract class RangedAttributeMixin implements TinySize.SmallestValue, GiantSize.BiggestValue {
	@Shadow
	@Final
	@Mutable
	private double minValue;

	@Shadow
	@Final
	@Mutable
	private double maxValue;

	@Override
	public void shrinkbeyond$setMinValue(double value) {
		this.minValue = value;
	}

	@Override
	public void shrinkbeyond$setMaxValue(double value) {
		this.maxValue = value;
	}
}
