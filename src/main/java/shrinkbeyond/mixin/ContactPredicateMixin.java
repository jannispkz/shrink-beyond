package shrinkbeyond.mixin;

import net.minecraft.advancements.critereon.BlockPredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.LocationPredicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;
import shrinkbeyond.interact.PixelContact;

/** Soul Speed asks which block someone moves on, and for pixels that is a pixel and not the block holding it. */
@Mixin(EntityPredicate.class)
abstract class ContactPredicateMixin {
	@Redirect(
		method = "matches(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/entity/Entity;)Z",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/advancements/critereon/LocationPredicate;matches(Lnet/minecraft/server/level/ServerLevel;DDD)Z"),
		slice = @Slice(from = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getBlockPosBelowThatAffectsMyMovement()Lnet/minecraft/core/BlockPos;"))
	)
	private boolean shrinkbeyond$movingOnPixels(
		LocationPredicate wanted, ServerLevel level, double x, double y, double z, ServerLevel same, Vec3 position, Entity entity
	) {
		BlockState on = PixelContact.movementState(entity);
		// Only questions about the kind of block can be answered for a pixel.
		if (on != null && wanted.block().flatMap(BlockPredicate::blocks).isPresent()) {
			return on.is(wanted.block().get().blocks().get());
		}
		return wanted.matches(level, x, y, z);
	}
}
