package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.giant.GiantTravel;

/** What being inside a block does to a giant: thorns, cactus and wither roses nothing, and portals only if they fit. */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class GiantTouchMixin {
	@Inject(method = "entityInside", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$brushAside(Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects, boolean precise, CallbackInfo info) {
		if (!GiantSize.isGiant(entity)) {
			return;
		}
		BlockState state = level.getBlockState(pos);
		if (state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.CACTUS) || state.is(Blocks.WITHER_ROSE) || !GiantTravel.fits(state, level, pos, entity)) {
			info.cancel();
		}
	}
}
