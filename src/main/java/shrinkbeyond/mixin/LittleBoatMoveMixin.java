package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import shrinkbeyond.little.LittleBoat;
import shrinkbeyond.size.TinySize;

@Mixin(value = ServerGamePacketListenerImpl.class, priority = 900)
abstract class LittleBoatMoveMixin {
	@Shadow
	public ServerPlayer player;

	/**
	 * The server trims this much off a boat before looking for walls, which is more than a little boat has. A mod that
	 * changes it for everyone goes first.
	 */
	@ModifyConstant(
		method = "handleMoveVehicle", constant = {@Constant(doubleValue = 0.0625, ordinal = 0), @Constant(doubleValue = 0.0625, ordinal = 2)},
		require = 0
	)
	private double shrinkbeyond$trimBySize(double trim) {
		return this.player.getRootVehicle() instanceof LittleBoat ? trim * TinySize.TINY_SCALE : trim;
	}
}
