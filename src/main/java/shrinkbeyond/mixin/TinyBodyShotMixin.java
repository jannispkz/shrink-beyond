package shrinkbeyond.mixin;

import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.size.TinySize;

/**
 * The game lets arrows and thrown things hit anyone they pass within a third of a block of, which is several widths of
 * someone tiny. That room goes with their size.
 */
@Mixin(ProjectileUtil.class)
abstract class TinyBodyShotMixin {
	private static final String SEARCH = "getEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;"
		+ "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;F)"
		+ "Lnet/minecraft/world/phys/EntityHitResult;";

	/** The room is added here, where it is known who it is for. */
	@Redirect(method = SEARCH, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;"))
	private static AABB shrinkbeyond$roomForTheirSize(
		Entity target, Level level, Entity shot, Vec3 from, Vec3 to, AABB area, Predicate<Entity> canHit, float room
	) {
		return GiantSize.bodyToHit(target, shot, from).inflate(room * TinySize.scaleOf(target));
	}

	/** And so not a second time. */
	@Redirect(method = SEARCH, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;inflate(D)Lnet/minecraft/world/phys/AABB;"))
	private static AABB shrinkbeyond$roomIsThere(AABB box, double room) {
		return box;
	}
}
