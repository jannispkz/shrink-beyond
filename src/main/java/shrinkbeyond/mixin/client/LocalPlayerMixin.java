package shrinkbeyond.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.size.TinySize;

@Mixin(LocalPlayer.class)
abstract class LocalPlayerMixin {
	/** Flying up and down in creative. */
	@Redirect(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Abilities;getFlyingSpeed()F"))
	private float shrinkbeyond$flySlower(Abilities abilities) {
		return (float) (abilities.getFlyingSpeed() * TinySize.scaleOf((LocalPlayer) (Object) this));
	}

	/** Seen through their own eyes, the rope a tiny player or a giant holds ends where their hand is. */
	@Inject(method = "getRopeHoldPosition", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$holdTheRopeInSight(float partial, CallbackInfoReturnable<Vec3> info) {
		LocalPlayer self = (LocalPlayer) (Object) this;
		if ((TinySize.isTiny(self) || GiantSize.isGiant(self)) && Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
			Vec3 eye = self.getEyePosition(partial);
			info.setReturnValue(eye.add(info.getReturnValue().subtract(eye).scale(self.getScale())));
		}
	}

	/** The game pushes players out of blocks by whole blocks, which would throw them out of every room. */
	@Inject(method = "suffocatesAt", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$stayInside(BlockPos pos, CallbackInfoReturnable<Boolean> info) {
		LocalPlayer self = (LocalPlayer) (Object) this;
		if (TinySize.isTiny(self) && TinyShapes.of(self.level().getBlockState(BlockPos.containing(pos.getX(), self.getY(), pos.getZ()))) != null) {
			info.setReturnValue(false);
		}
	}

	/** Auto jump measures in whole blocks, which makes a tiny player hop all the time. */
	@Inject(method = "canAutoJump", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$noAutoJump(CallbackInfoReturnable<Boolean> info) {
		if (TinySize.isTiny((LocalPlayer) (Object) this)) {
			info.setReturnValue(false);
		}
	}
}
