package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TurtleEggBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinySize;

@Mixin(TurtleEggBlock.class)
abstract class TinyTurtleEggMixin {
	/** Someone tiny weighs far too little to crack a turtle egg, by walking or by jumping on it. */
	@Inject(method = "canDestroyEgg", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$tooLight(Level level, Entity entity, CallbackInfoReturnable<Boolean> info) {
		if (TinySize.isTiny(entity) || TinyAnimals.is(entity)) {
			info.setReturnValue(false);
		}
	}
}
