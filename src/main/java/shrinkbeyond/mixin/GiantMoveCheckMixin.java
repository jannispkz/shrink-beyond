package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import shrinkbeyond.giant.GiantSize;

/**
 * A server pulls back whoever moves too fast, which would be every giant in a dive. A mod that lifts this limit for
 * everyone goes first.
 */
@Mixin(value = ServerGamePacketListenerImpl.class, priority = 900)
abstract class GiantMoveCheckMixin {
	@Shadow
	public ServerPlayer player;

	/** The limit is on the distance squared. */
	@ModifyConstant(method = "handlePlayerPositionChange", constant = {@Constant(floatValue = 100.0F), @Constant(floatValue = 300.0F)}, require = 0)
	private float shrinkbeyond$allowLongStrides(float limit) {
		double pace = GiantSize.pace(this.player);
		return (float) (limit * pace * pace);
	}
}
