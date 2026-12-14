package shrinkbeyond.mixin;

import java.util.function.BiPredicate;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.sensing.TemptingSensor;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.interact.TinyFood;

/** The same for the newer kind of animals, with brains. */
@Mixin(TemptingSensor.class)
abstract class TinyFoodSensorMixin {
	@SuppressWarnings("unchecked")
	@Redirect(method = "isTemptation", at = @At(value = "INVOKE", target = "Ljava/util/function/BiPredicate;test(Ljava/lang/Object;Ljava/lang/Object;)Z"))
	private boolean shrinkbeyond$smellTinyFood(BiPredicate<?, ?> food, Object mob, Object held) {
		return ((BiPredicate<PathfinderMob, ItemStack>) food).test((PathfinderMob) mob, TinyFood.seenBy((PathfinderMob) mob, (ItemStack) held));
	}
}
