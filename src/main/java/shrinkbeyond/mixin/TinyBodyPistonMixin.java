package shrinkbeyond.mixin;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.interact.Bounces;

@Mixin(PistonMovingBlockEntity.class)
abstract class TinyBodyPistonMixin {
	@Shadow
	private static void moveEntityByPiston(Direction noClip, Entity entity, double distance, Direction direction) {
		throw new AssertionError();
	}

	@Redirect(
		method = "moveCollidedEntities",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/piston/PistonMovingBlockEntity;moveEntityByPiston(Lnet/minecraft/core/Direction;Lnet/minecraft/world/entity/Entity;DLnet/minecraft/core/Direction;)V"
		)
	)
	private static void shrinkbeyond$fling(Direction noClip, Entity entity, double distance, Direction direction) {
		moveEntityByPiston(noClip, entity, distance, direction);
		Bounces.fling(entity, direction);
	}
}
