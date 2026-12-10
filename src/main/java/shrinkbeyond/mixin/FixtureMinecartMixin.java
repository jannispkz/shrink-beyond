package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.interact.Fixtures;

/** Carts stop where a rail was cut through. */
@Mixin(AbstractMinecart.class)
abstract class FixtureMinecartMixin {
	@Inject(method = "moveAlongTrack", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$stopAtGaps(BlockPos pos, BlockState state, CallbackInfo info) {
		AbstractMinecart cart = (AbstractMinecart) (Object) this;
		if (Fixtures.hasGap(cart.level(), pos, state)) {
			cart.setDeltaMovement(Vec3.ZERO);
			info.cancel();
		}
	}
}
