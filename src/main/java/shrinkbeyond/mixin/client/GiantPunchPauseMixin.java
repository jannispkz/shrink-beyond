package shrinkbeyond.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.giant.GiantHand;

/** A hand that takes a whole hole with it does not hit again at once, even with the button held down. */
@Mixin(MultiPlayerGameMode.class)
abstract class GiantPunchPauseMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	@Shadow
	private int destroyDelay;

	@Inject(method = "destroyBlock", at = @At("RETURN"))
	private void shrinkbeyond$swingBack(BlockPos pos, CallbackInfoReturnable<Boolean> result) {
		if (result.getReturnValueZ() && this.minecraft.player != null) {
			this.destroyDelay = Math.max(this.destroyDelay, GiantHand.pause(this.minecraft.player));
		}
	}
}
