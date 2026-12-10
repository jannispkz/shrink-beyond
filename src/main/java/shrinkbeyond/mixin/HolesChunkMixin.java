package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.interact.Holes;

@Mixin(LevelChunk.class)
abstract class HolesChunkMixin {
	@Shadow
	@Final
	Level level;

	@Inject(method = "setBlockState", at = @At("HEAD"))
	private void shrinkbeyond$forgetHoles(BlockPos pos, BlockState state, boolean moved, CallbackInfoReturnable<BlockState> info) {
		if (this.level instanceof ServerLevel server) {
			Holes.changing(server, pos, state);
		}
	}
}
