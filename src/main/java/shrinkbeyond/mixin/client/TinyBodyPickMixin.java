package shrinkbeyond.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.size.TinySize;

@Mixin(Entity.class)
abstract class TinyBodyPickMixin {
	/** Someone a pixel wide is very hard to click. With an empty hand, near enough picks them up. */
	@Inject(method = "getPickRadius", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$easierToGrab(CallbackInfoReturnable<Float> info) {
		Player me = Minecraft.getInstance().player;
		Entity self = (Entity) (Object) this;
		if (me != null && TinySize.isTiny(self) && !TinySize.isSpeck(self) && !TinySize.isTiny(me) && me.getMainHandItem().isEmpty()) {
			info.setReturnValue(0.1F);
		} else if (me != null && self instanceof Player && GiantSize.isHuge(me) && !GiantSize.isGiant(self) && !TinySize.isTiny(self)
			&& me.getMainHandItem().isEmpty()) {
			// Seen from as high up as a house, a friend of normal size is just as hard to click.
			info.setReturnValue((float) (GiantSize.scaleOf(me) / 32.0));
		}
	}
}
