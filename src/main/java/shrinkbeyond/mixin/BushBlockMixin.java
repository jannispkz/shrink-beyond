package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.pixel.Pixels;

/** Digging a tunnel under a flower should not make the flower pop off. */
@Mixin(VegetationBlock.class)
abstract class BushBlockMixin {
	@Redirect(
		method = "canSurvive",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/LevelReader;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;")
	)
	private BlockState shrinkbeyond$growOnPixels(LevelReader level, BlockPos pos) {
		return Pixels.mainMaterial(level, pos, level.getBlockState(pos));
	}
}
