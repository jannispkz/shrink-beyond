package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.interact.PixelContact;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.size.TinySize;

/** The game asks the block how fast and how high, but blocks of pixels are different from spot to spot. */
@Mixin(Entity.class)
abstract class ContactEntityMixin {
	@Inject(method = "getBlockSpeedFactor", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$slowOnPixels(CallbackInfoReturnable<Float> info) {
		info.setReturnValue(PixelContact.speedFactor((Entity) (Object) this, info.getReturnValueF()));
	}

	@Inject(method = "getBlockJumpFactor", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$jumpOffPixels(CallbackInfoReturnable<Float> info) {
		info.setReturnValue(PixelContact.jumpFactor((Entity) (Object) this, info.getReturnValueF()));
	}

	/** A tiny item looks a whole block down for the ground, far past the little ice or slime it lies on. */
	@Inject(method = "getOnPos(F)Lnet/minecraft/core/BlockPos;", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$lieOnPixels(float below, CallbackInfoReturnable<BlockPos> info) {
		Entity self = (Entity) (Object) this;
		if (self instanceof ItemEntity && TinySize.fitsInTinyPlaces(self) && self.mainSupportingBlockPos.isPresent()
			&& self.level().getBlockState(self.mainSupportingBlockPos.get()).getBlock() instanceof PixelBlock) {
			info.setReturnValue(self.mainSupportingBlockPos.get());
		}
	}
}
