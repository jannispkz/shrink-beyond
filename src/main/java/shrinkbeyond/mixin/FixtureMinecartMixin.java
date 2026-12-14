package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.MinecartBehavior;
import net.minecraft.world.entity.vehicle.minecart.NewMinecartBehavior;
import net.minecraft.world.entity.vehicle.minecart.OldMinecartBehavior;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.interact.Fixtures;

/** Carts stop where a rail was cut through. */
@Mixin({OldMinecartBehavior.class, NewMinecartBehavior.class})
abstract class FixtureMinecartMixin extends MinecartBehavior {
	private FixtureMinecartMixin(AbstractMinecart minecart) {
		super(minecart);
	}

	@Inject(method = "moveAlongTrack", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$stopAtGaps(ServerLevel level, CallbackInfo info) {
		BlockPos pos = this.minecart.getCurrentBlockPosOrRailBelow();
		if (Fixtures.hasGap(level, pos, level.getBlockState(pos))) {
			this.minecart.setDeltaMovement(Vec3.ZERO);
			info.cancel();
		}
	}
}
