package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.pixel.Pixels;

/** Living inside a tree trunk should not make its leaves fall off. */
@Mixin(LeavesBlock.class)
abstract class LeavesBlockMixin {
	@Redirect(
		method = "updateDistance",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/LevelAccessor;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;")
	)
	private static BlockState shrinkbeyond$countPixelLogs(LevelAccessor level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		BlockState material = Pixels.mainMaterial(level, pos, state);
		return material.is(BlockTags.LOGS) ? material : state;
	}
}
