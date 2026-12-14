package shrinkbeyond.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.interact.Blasts;
import shrinkbeyond.size.TinySize;

@Mixin(ServerExplosion.class)
abstract class TinyBlastMixin {
	/** Who is being thrown right now. */
	@Unique
	private Entity shrinkbeyond$thrown;

	@Redirect(method = "hurtEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isPushedByExplosions()Z"))
	private boolean shrinkbeyond$whoIsThrown(Entity entity) {
		this.shrinkbeyond$thrown = entity;
		return entity.isPushedByExplosions();
	}

	/** A player's own game is told this as well, and moves them by it. */
	@Redirect(method = "hurtEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;scale(D)Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 shrinkbeyond$throwNoFurtherThanAPiston(Vec3 direction, double power) {
		Vec3 push = direction.scale(power);
		Vec3 before = this.shrinkbeyond$thrown.getDeltaMovement();
		Vec3 after = before.add(push);
		Vec3 limited = Blasts.limit(this.shrinkbeyond$thrown, before, after);
		return limited == after ? push : limited.subtract(before);
	}

	/** That is all there is to take off, while other pushes get weaker for someone tiny, see EntityMixin. */
	@Redirect(method = "hurtEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;pushFromExplosion(Lnet/minecraft/world/phys/Vec3;)V"))
	private void shrinkbeyond$throwThem(Entity entity, Vec3 push) {
		if (TinySize.isTiny(entity)) {
			entity.addDeltaMovement(push);
			entity.needsSync = true;
		} else {
			entity.pushFromExplosion(push);
		}
	}
}
