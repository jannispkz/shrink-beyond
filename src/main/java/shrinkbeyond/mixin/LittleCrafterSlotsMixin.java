package shrinkbeyond.mixin;

import net.minecraft.network.protocol.game.ServerboundContainerSlotStateChangedPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.inventory.CrafterMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.play.LittleCrafter;

/** The game only shuts slots of crafters that are blocks, not those of little ones. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class LittleCrafterSlotsMixin {
	@Shadow
	public ServerPlayer player;

	@Inject(method = "handleContainerSlotStateChanged", at = @At("TAIL"))
	private void shrinkbeyond$shutLittleSlots(ServerboundContainerSlotStateChangedPacket packet, CallbackInfo info) {
		if (!this.player.isSpectator() && packet.containerId() == this.player.containerMenu.containerId
			&& this.player.containerMenu instanceof CrafterMenu menu && menu.getContainer() instanceof LittleCrafter crafter) {
			crafter.setSlotState(packet.slotId(), packet.newState());
		}
	}
}
