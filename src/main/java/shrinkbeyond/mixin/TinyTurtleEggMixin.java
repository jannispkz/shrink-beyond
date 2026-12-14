package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.TurtleEggBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.giant.Company;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinySize;

@Mixin(TurtleEggBlock.class)
abstract class TinyTurtleEggMixin {
	/**
	 * Someone tiny weighs far too little to crack a turtle egg, by walking or by jumping on it. A giant who watches
	 * where they put their feet does not crack one either, also not coming down from a ledge.
	 */
	@Inject(method = "canDestroyEgg", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$leaveItWhole(ServerLevel level, BlockPos pos, Entity entity, CallbackInfoReturnable<Boolean> info) {
		if (TinySize.isTiny(entity) || TinyAnimals.is(entity) || Company.isCareful(entity)) {
			info.setReturnValue(false);
		}
	}
}
