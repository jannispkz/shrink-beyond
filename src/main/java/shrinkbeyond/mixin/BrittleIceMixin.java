package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.BrittleIceBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.giant.Company;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinySize;

@Mixin(BrittleIceBlock.class)
abstract class BrittleIceMixin {
	/** Ice too thin for anyone else holds up someone tiny, who weighs next to nothing, and a giant who treads lightly. */
	@Inject(method = "shouldEntityIncreaseCracking", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$holdUp(Entity entity, BlockPos pos, ServerLevel level, CallbackInfoReturnable<Boolean> info) {
		if (TinySize.isTiny(entity) || TinyAnimals.is(entity) || Company.isCareful(entity)) {
			info.setReturnValue(false);
		}
	}
}
