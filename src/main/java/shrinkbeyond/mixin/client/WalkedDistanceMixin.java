package shrinkbeyond.mixin.client;

import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.size.TinyMovement;

/** The bobbing view follows the distance walked, counted in steps of the player's own size. */
@Mixin(AbstractClientPlayer.class)
abstract class WalkedDistanceMixin {
	@ModifyVariable(method = "addWalkedDistance", at = @At("HEAD"), argsOnly = true)
	private float shrinkbeyond$countOwnSteps(float distance) {
		AbstractClientPlayer player = (AbstractClientPlayer) (Object) this;
		return (float) (distance / (TinyMovement.stride(player) * GiantSize.scaleOf(player)));
	}
}
