package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.interact.PixelContact;
import shrinkbeyond.pixel.PixelBlock;

/** What someone bounces on can be a pixel, and slime throws tiny players higher each time. */
@Mixin(Entity.class)
abstract class TinyBounceMixin {
	@Inject(method = "getBlockBounciness", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$bounceOnPixels(Block onBlock, CallbackInfoReturnable<Double> info) {
		double bounciness = PixelContact.bounciness((Entity) (Object) this, onBlock);
		if (bounciness >= 0.0) {
			info.setReturnValue(bounciness);
		}
	}

	/** The splashes of a big column are as wide as a block. */
	@Inject(method = "sendBubbleColumnParticles", at = @At("HEAD"), cancellable = true)
	private static void shrinkbeyond$noBigSplash(Level level, BlockPos pos, CallbackInfo info) {
		if (level.getBlockState(pos).getBlock() instanceof PixelBlock) {
			info.cancel();
		}
	}
}
