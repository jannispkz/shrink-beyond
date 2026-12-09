package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.size.TinySize;

@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class BlockStateBaseMixin {
	/** What a tiny player or item bumps into. The second one keeps the camera behind them inside a room as well. */
	@Inject(
		method = {
			"getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
			"getVisualShape"
		},
		at = @At("HEAD"),
		cancellable = true
	)
	private void shrinkbeyond$fitThroughHoles(BlockGetter level, BlockPos pos, CollisionContext context, CallbackInfoReturnable<VoxelShape> info) {
		if (context instanceof EntityCollisionContext entity && TinySize.fitsInTinyPlaces(entity.getEntity())) {
			VoxelShape shape = TinyShapes.of((BlockState) (Object) this, level, pos);
			if (shape != null) {
				BlockState state = (BlockState) (Object) this;
				// Plants are drawn a bit off the middle, differently from place to place.
				if (state.hasOffsetFunction()) {
					Vec3 offset = state.getOffset(level, pos);
					shape = shape.move(offset.x, offset.y, offset.z);
				}
				info.setReturnValue(shape);
			}
		}
	}
}
