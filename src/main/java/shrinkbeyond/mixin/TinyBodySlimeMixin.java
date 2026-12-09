package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.SlimeBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.interact.Bounces;

@Mixin(SlimeBlock.class)
abstract class TinyBodySlimeMixin {
	@Inject(method = "updateEntityAfterFallOn", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$bounceHigher(BlockGetter level, Entity entity, CallbackInfo info) {
		if (Bounces.bounce(entity)) {
			info.cancel();
		}
	}
}
