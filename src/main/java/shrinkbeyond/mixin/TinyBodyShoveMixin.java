package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.size.TinySize;

/** What happens when two bodies walk into each other. */
@Mixin(Entity.class)
abstract class TinyBodyShoveMixin {
	/** The game leaves two alone who are closer together than this, which is a good part of someone tiny. */
	@ModifyConstant(method = "push(Lnet/minecraft/world/entity/Entity;)V", constant = @Constant(doubleValue = 0.01F))
	private double shrinkbeyond$closeForTheirSize(double closest, Entity other) {
		return closest * Math.max(TinySize.scaleOf((Entity) (Object) this), TinySize.scaleOf(other));
	}

	/** Called once for each of the two, with the push away from the other one. */
	@Redirect(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;push(DDD)V"))
	private void shrinkbeyond$shoveByWeight(Entity pushed, double x, double y, double z, Entity other) {
		double theirs = shrinkbeyond$weighs(pushed);
		double pushers = shrinkbeyond$weighs(pushed == other ? (Entity) (Object) this : other);
		double strength = 1.0;
		if (pushers < theirs) {
			// A smaller body is far too light to get a bigger one anywhere.
			strength = Math.pow(pushers / theirs, 2);
		} else if (pushers == theirs && theirs < 1.0) {
			// The game pushes harder the further apart they are in blocks, which between two tiny ones is hardly at all.
			strength = 1.0 / Math.sqrt(theirs);
		}
		pushed.push(x * strength, y, z * strength);
	}

	/** How big a body is for its weight: less than 1 for the tiny, more for giants. */
	@Unique
	private static double shrinkbeyond$weighs(Entity body) {
		return TinySize.scaleOf(body) * GiantSize.scaleOf(body);
	}
}
