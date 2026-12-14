package shrinkbeyond.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.client.LastingSounds;
import shrinkbeyond.client.TravelView;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Shadow
	private void updateLevelInEngines(ClientLevel level, boolean stopSound) {
		throw new AssertionError();
	}

	/** Normally all sounds stop, which would give away that the player is in another world. */
	@Redirect(
		method = "setLevel",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;updateLevelInEngines(Lnet/minecraft/client/multiplayer/ClientLevel;)V")
	)
	private void shrinkbeyond$keepSounds(Minecraft client, ClientLevel level) {
		this.updateLevelInEngines(level, !TravelView.isWaiting());
		if (TravelView.isWaiting()) {
			LastingSounds.leave();
		}
	}
}
