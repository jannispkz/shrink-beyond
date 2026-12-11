package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TamableAnimal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import shrinkbeyond.giant.GiantSize;

/** A sitting pet stays put, and says for itself when its lead breaks. */
@Mixin(TamableAnimal.class)
abstract class GiantLeadPetMixin {
	@ModifyConstant(method = "handleLeashAtDistance", constant = @Constant(floatValue = 10.0F))
	private float shrinkbeyond$breaksFurtherOff(float length, Entity holder) {
		return (float) (length * GiantSize.scaleOf(holder));
	}
}
