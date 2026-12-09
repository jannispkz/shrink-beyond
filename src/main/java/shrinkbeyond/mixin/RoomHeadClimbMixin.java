package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.interact.Rooms;
import shrinkbeyond.size.TinySize;

@Mixin(LivingEntity.class)
abstract class RoomHeadClimbMixin {
	/** The face of a hollow head is climbed like a ladder, up to its eyes. */
	@Inject(method = "onClimbable", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$climbFace(CallbackInfoReturnable<Boolean> info) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (TinySize.isTiny(self) && !self.isSpectator()) {
			BlockPos pos = self.blockPosition();
			if (Rooms.isAtFace(self.level().getBlockState(pos), self.position().subtract(Vec3.atLowerCornerOf(pos)))) {
				info.setReturnValue(true);
			}
		}
	}
}
