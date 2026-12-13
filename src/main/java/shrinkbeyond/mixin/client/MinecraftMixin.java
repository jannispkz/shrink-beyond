package shrinkbeyond.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.client.LastingSounds;
import shrinkbeyond.client.TravelView;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Shadow
	private void updateScreenAndTick(Screen screen) {
		throw new AssertionError();
	}

	/** This also stops all sounds, which would give away that the player is in another world. */
	@Redirect(method = "setLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;updateScreenAndTick(Lnet/minecraft/client/gui/screens/Screen;)V"))
	private void shrinkbeyond$skipLoadingScreen(Minecraft client, Screen screen) {
		if (!TravelView.isWaiting()) {
			this.updateScreenAndTick(screen);
		} else {
			LastingSounds.leave();
		}
	}
}
