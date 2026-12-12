package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.circuit.Burning;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.circuit.Hidden;
import shrinkbeyond.pixel.PixelBlock;

/** Little fire in the hidden world, and what big fire does to dug blocks. */
@Mixin(FireBlock.class)
abstract class CircuitFireMixin {
	/** A flame that got past what the hidden world looks after goes out, or it would burn there for nobody. */
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$noStrayFlames(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo info) {
		if (Circuits.isHidden(level) && Hidden.owner(pos) == null) {
			level.removeBlock(pos, false);
			info.cancel();
		}
	}

	/** What burns away in the hidden world must not drop its piece, as it would when anything else takes it. */
	@Inject(method = "checkBurnOut", at = @At(
		value = "INVOKE",
		target = "Lnet/minecraft/world/level/block/state/BlockState;onCaughtFire(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lnet/minecraft/world/entity/LivingEntity;)V"
	))
	private void shrinkbeyond$remember(Level level, BlockPos pos, int chance, RandomSource random, int age, Direction face, CallbackInfo info) {
		if (Circuits.isHidden(level)) {
			Burning.burnt(pos);
		} else if (level instanceof ServerLevel server) {
			PixelBlock.burn(server, pos, face);
		}
	}
}
