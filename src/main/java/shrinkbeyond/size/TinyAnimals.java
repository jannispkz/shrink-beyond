package shrinkbeyond.size;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.monster.Spider;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.BabyEntitySpawnEvent;

/**
 * Animals the size of tiny players, which so far means what comes out of a tiny egg, little golems and tiny spiders. Their size is the same attribute
 * modifier players have, so it saves and syncs by itself, and they stay that size when they grow up.
 */
public final class TinyAnimals {
	private TinyAnimals() {
	}

	static void register() {
		// Two tiny ones have a tiny young one.
		MinecraftForge.EVENT_BUS.addListener((BabyEntitySpawnEvent event) -> {
			if (is(event.getParentA()) && is(event.getParentB()) && event.getChild() instanceof Animal child) {
				shrink(child);
			}
		});
	}

	public static boolean is(Entity entity) {
		return (entity instanceof Animal || entity instanceof AbstractGolem || entity instanceof Spider) && ((LivingEntity) entity).getAttributes() != null
			&& ((LivingEntity) entity).getAttribute(Attributes.SCALE).hasModifier(TinySize.MODIFIER);
	}

	/** A tiny egg breaks, and as often as with a normal one there is a chick in it, and rarely four. */
	public static void hatch(ServerLevel level, Entity egg) {
		if (level.random.nextInt(8) != 0) {
			return;
		}
		int chicks = level.random.nextInt(32) == 0 ? 4 : 1;
		for (int i = 0; i < chicks; i++) {
			Chicken chick = EntityType.CHICKEN.create(level);
			if (chick == null) {
				return;
			}
			chick.setAge(-24000);
			chick.moveTo(egg.getX(), egg.getY(), egg.getZ(), egg.getYRot(), 0.0F);
			shrink(chick);
			if (!chick.fudgePositionAfterSizeChange(EntityDimensions.fixed(0.0F, 0.0F))) {
				return;
			}
			level.addFreshEntity(chick);
		}
	}

	public static void shrink(Mob mob) {
		TinySize.setScale(mob, TinySize.TINY_SCALE);
		mob.refreshDimensions();
	}
}
