package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.giant.GiantHand;

/** A giant who digs out a block takes a lump around it along. Only once the block itself really went. */
@Mixin(ServerPlayerGameMode.class)
public class GiantHandMixin {
	@Shadow
	protected ServerLevel level;

	@Shadow
	@Final
	protected ServerPlayer player;

	@Unique
	private BlockState shrinkbeyond$aimed;

	@Unique
	private boolean shrinkbeyond$held;

	@Inject(method = "destroyBlock", at = @At("HEAD"))
	private void shrinkbeyond$aim(BlockPos pos, CallbackInfoReturnable<Boolean> result) {
		this.shrinkbeyond$aimed = this.level.getBlockState(pos);
		this.shrinkbeyond$held = !this.player.getMainHandItem().isEmpty();
	}

	@Inject(method = "destroyBlock", at = @At("RETURN"))
	private void shrinkbeyond$lump(BlockPos pos, CallbackInfoReturnable<Boolean> result) {
		if (result.getReturnValueZ() && !this.shrinkbeyond$aimed.isAir()) {
			GiantHand.dug(this.player, pos.immutable(), this.shrinkbeyond$aimed, this.shrinkbeyond$held);
		}
	}
}
