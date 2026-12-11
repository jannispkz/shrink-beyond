package shrinkbeyond.mixin;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

@Mixin(Player.class)
abstract class TravelPlayerMixin {
	/**
	 * The game puts the hand holding a rope so far from the feet, which for someone tiny is under the floor, and for a
	 * giant up by their chin.
	 */
	@Inject(method = "getRopeHoldPosition", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$holdTheRope(float partial, CallbackInfoReturnable<Vec3> info) {
		Player self = (Player) (Object) this;
		if (!TinySize.isTiny(self) && !GiantSize.isGiant(self)) {
			return;
		}
		double scale = self.getScale();
		Vec3 feet = self.getPosition(partial);
		Vec3 hand = info.getReturnValue().subtract(feet);
		// Standing, the hand is measured a block down from the top of the head. The body the game gives the biggest giants
		// is smaller than they look, so its top is not their head.
		double head = (hand.y + 1.0) * (GiantSize.isGiant(self) ? scale / GiantSize.bodyScale(self) : 1.0);
		info.setReturnValue(self.isFallFlying() || self.isAutoSpinAttack() || self.isVisuallySwimming()
			? feet.add(hand.scale(scale))
			: feet.add(hand.x * scale, head - scale, hand.z * scale));
	}

	/** A tiny spyglass brings things closer too. */
	@Inject(method = "isScoping", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$lookThroughATinyOne(CallbackInfoReturnable<Boolean> info) {
		Player self = (Player) (Object) this;
		if (self.isUsingItem() && TinyItem.isTiny(self.getUseItem()) && TinyItem.grow(self.getUseItem()).is(Items.SPYGLASS)) {
			info.setReturnValue(true);
		}
	}
}
