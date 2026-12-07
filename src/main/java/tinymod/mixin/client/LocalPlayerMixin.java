package tinymod.mixin.client;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Abilities;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import tinymod.size.TinySize;

@Mixin(LocalPlayer.class)
abstract class LocalPlayerMixin {
	/** Flying up and down in creative. */
	@Redirect(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Abilities;getFlyingSpeed()F"))
	private float tinymod$flySlower(Abilities abilities) {
		return (float) (abilities.getFlyingSpeed() * TinySize.scaleOf((LocalPlayer) (Object) this));
	}

	/** Auto jump measures in whole blocks, which makes a tiny player hop all the time. */
	@Inject(method = "canAutoJump", at = @At("HEAD"), cancellable = true)
	private void tinymod$noAutoJump(CallbackInfoReturnable<Boolean> info) {
		if (TinySize.isTiny((LocalPlayer) (Object) this)) {
			info.setReturnValue(false);
		}
	}
}
