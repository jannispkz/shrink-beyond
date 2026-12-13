package shrinkbeyond.mixin;

import java.util.List;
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

/** Giants can be hit anywhere, by hand and by whatever flies, and not only close to their feet. See {@link TinyBodyShotMixin} too. */
@Mixin(ProjectileUtil.class)
abstract class GiantShotMixin {
	private static final String BY_HAND = "getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;"
		+ "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;";

	@Redirect(
		method = "*",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;")
	)
	private static List<Entity> shrinkbeyond$noticeGiants(Level level, Entity except, AABB area, Predicate<? super Entity> wanted) {
		return GiantSize.addGiants(level, except, area, wanted, level.getEntities(except, area, wanted));
	}

	@Redirect(method = BY_HAND, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;"))
	private static AABB shrinkbeyond$hitThemAnywhere(
		Entity target, Entity by, Vec3 from, Vec3 to, AABB area, Predicate<Entity> canHit, double nearest
	) {
		return GiantSize.bodyToHit(target, by, from);
	}
}
