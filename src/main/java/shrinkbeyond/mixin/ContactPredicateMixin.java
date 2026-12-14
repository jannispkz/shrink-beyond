package shrinkbeyond.mixin;

import net.minecraft.advancements.predicates.BlockPredicate;
import net.minecraft.advancements.predicates.LocationPredicate;
import net.minecraft.advancements.predicates.entity.MovementAffectedByPredicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.interact.PixelContact;

/** Soul Speed asks which block someone moves on, and for pixels that is a pixel and not the block holding it. */
@Mixin(MovementAffectedByPredicate.class)
abstract class ContactPredicateMixin {
	@Redirect(
		method = "matches",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/advancements/predicates/LocationPredicate;matches(Lnet/minecraft/server/level/ServerLevel;DDD)Z")
	)
	private boolean shrinkbeyond$movingOnPixels(
		LocationPredicate wanted, ServerLevel level, double x, double y, double z, Entity entity, ServerLevel same, Vec3 position
	) {
		BlockState on = PixelContact.movementState(entity);
		// Only questions about the kind of block can be answered for a pixel.
		if (on != null && wanted.block().flatMap(BlockPredicate::blocks).isPresent()) {
			return on.is(wanted.block().get().blocks().get());
		}
		return wanted.matches(level, x, y, z);
	}
}
