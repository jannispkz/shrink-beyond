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
import shrinkbeyond.interact.Foliage;
import shrinkbeyond.interact.Openings;
import shrinkbeyond.size.TinySize;

/** Foliage and string, which tiny players get into or onto depending on where they come from. */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class GapBlockStateMixin {
	@Inject(
		method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
		at = @At("HEAD"),
		cancellable = true
	)
	private void shrinkbeyond$getIn(BlockGetter level, BlockPos pos, CollisionContext context, CallbackInfoReturnable<VoxelShape> info) {
		if (context instanceof EntityCollisionContext entity && TinySize.isTiny(entity.getEntity())) {
			VoxelShape shape = Openings.collision(level, pos, (BlockState) (Object) this, context);
			if (shape != null) {
				info.setReturnValue(shape);
			}
		}
	}

	/** The camera behind a tiny player in a tree would otherwise be pushed into their face. */
	@Inject(method = "getVisualShape", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$seeThroughFoliage(BlockGetter level, BlockPos pos, CollisionContext context, CallbackInfoReturnable<VoxelShape> info) {
		if (context instanceof EntityCollisionContext entity
			&& TinySize.isTiny(entity.getEntity())
			&& Foliage.shape(level, pos, (BlockState) (Object) this) != null) {
			info.setReturnValue(Shapes.empty());
		}
	}

	/** Inside foliage you point past what is around your head, or it would be all you can ever point at. */
	@Inject(
		method = "getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
		at = @At("HEAD"),
		cancellable = true
	)
	private void shrinkbeyond$pointPast(BlockGetter level, BlockPos pos, CollisionContext context, CallbackInfoReturnable<VoxelShape> info) {
		if (context instanceof EntityCollisionContext entity
			&& TinySize.isTiny(entity.getEntity())
			&& BlockPos.containing(entity.getEntity().getEyePosition()).equals(pos)
			&& Foliage.shape(level, pos, (BlockState) (Object) this) != null) {
			info.setReturnValue(Shapes.empty());
		}
	}
}
