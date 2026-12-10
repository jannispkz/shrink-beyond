package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.giant.Crushing;

/** Walls are no obstacle to giants. The visual shape is what the camera behind them bumps into. */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class CrushableShapeMixin {
	@Inject(
		method = {
			"getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
			"getVisualShape"
		},
		at = @At("RETURN"),
		cancellable = true
	)
	private void shrinkbeyond$walkThrough(BlockGetter level, BlockPos pos, CollisionContext context, CallbackInfoReturnable<VoxelShape> shape) {
		if (context instanceof EntityCollisionContext entity
			&& Crushing.walksThrough(entity, (BlockState) (Object) this, level, pos, shape.getReturnValue())) {
			shape.setReturnValue(Shapes.empty());
		}
	}
}
