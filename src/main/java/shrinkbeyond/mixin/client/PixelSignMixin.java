package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.blockentity.SignRenderer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.client.PixelSign;

/** Leaves out the game's own board and post where the sign is drawn from pixels, and moves the writing onto them. */
@Mixin(SignRenderer.class)
abstract class PixelSignMixin {
	@Inject(method = "renderSign", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$noBoard(CallbackInfo info) {
		if (PixelSign.isDrawn()) {
			info.cancel();
		}
	}

	@Inject(method = "getTextOffset", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$moveText(CallbackInfoReturnable<Vec3> info) {
		info.setReturnValue(PixelSign.textOffset(info.getReturnValue()));
	}
}
