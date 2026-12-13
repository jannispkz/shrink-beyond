package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinyOrbs;

/** Tiny animals that have a young one give a tiny bit of experience. */
@Mixin(Animal.class)
abstract class TinyBreedingMixin {
	@ModifyArg(
		method = "finalizeSpawnChildFromBreeding",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z")
	)
	private Entity shrinkbeyond$tinyExperience(Entity orb) {
		return orb instanceof ExperienceOrb normal && TinyAnimals.is((Entity) (Object) this) && orb.level() instanceof ServerLevel level
			? TinyOrbs.create(level, orb.position(), TinyOrbs.share(normal.getValue()))
			: orb;
	}
}
