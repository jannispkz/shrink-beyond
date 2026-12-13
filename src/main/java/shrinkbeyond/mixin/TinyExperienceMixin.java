package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.size.TinyOrbs;

/** Somebody tiny drops tiny experience, and a tiny creature only as much as there is in it. */
@Mixin(LivingEntity.class)
abstract class TinyExperienceMixin {
	@Redirect(
		method = "dropExperience",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ExperienceOrb;award(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;I)V")
	)
	private void shrinkbeyond$dropTiny(ServerLevel level, Vec3 at, int amount) {
		TinyOrbs.drop((LivingEntity) (Object) this, level, at, amount);
	}
}
