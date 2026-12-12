package shrinkbeyond.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.sounds.MusicManager;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.TravelView;

/**
 * Changing size should not feel like going to another world, so nothing may interrupt the game. Another mod that has its
 * own idea of the music here gets its way.
 */
@Mixin(value = ClientPacketListener.class, priority = 900)
abstract class ClientPacketListenerMixin {
	@Redirect(method = "startWaitingForNewLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;setScreen(Lnet/minecraft/client/gui/screens/Screen;)V"))
	private void shrinkbeyond$skipLoadingScreen(Minecraft client, Screen screen) {
		if (!TravelView.isWaiting()) {
			client.setScreen(screen);
		} else if (client.screen != null) {
			client.setScreen(null);
		}
	}

	@Redirect(method = "handleRespawn", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sounds/MusicManager;stopPlaying()V"), require = 0)
	private void shrinkbeyond$keepMusic(MusicManager music) {
		if (!TravelView.isWaiting()) {
			music.stopPlaying();
		}
	}

	@Inject(method = "handleRespawn", at = @At("TAIL"))
	private void shrinkbeyond$keepLooking(ClientboundRespawnPacket packet, CallbackInfo info) {
		TravelView.restoreLook(Minecraft.getInstance().player, false);
	}

	@Inject(method = "handleMovePlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;setPos(DDD)V"))
	private void shrinkbeyond$rememberLook(ClientboundPlayerPositionPacket packet, CallbackInfo info) {
		TravelView.rememberLook(Minecraft.getInstance().player);
	}

	@Inject(method = "handleMovePlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/Connection;send(Lnet/minecraft/network/protocol/Packet;)V", ordinal = 0))
	private void shrinkbeyond$keepLookingThere(ClientboundPlayerPositionPacket packet, CallbackInfo info) {
		TravelView.restoreLook(Minecraft.getInstance().player, true);
	}
}
