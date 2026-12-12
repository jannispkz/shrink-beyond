package shrinkbeyond.mixin;

import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The desk of a lectern sticks out of its block, and to tiny players it is solid. The game only looks for that where it was told to. */
@Mixin(targets = "net.minecraft.world.level.block.state.BlockBehaviour$BlockStateBase$Cache")
abstract class LecternReachMixin {
	@Shadow
	@Final
	@Mutable
	protected boolean largeCollisionShape;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void shrinkbeyond$sticksOut(BlockState state, CallbackInfo info) {
		this.largeCollisionShape |= state.getBlock() instanceof LecternBlock;
	}
}
