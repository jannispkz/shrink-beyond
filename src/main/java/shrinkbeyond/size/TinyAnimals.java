package shrinkbeyond.size;

import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.item.ItemStack;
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
		BabyEntitySpawnEvent.BUS.addListener(event -> {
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
	public static void hatch(ServerLevel level, Entity egg, ItemStack kind) {
		if (level.getRandom().nextInt(8) != 0) {
			return;
		}
		int chicks = level.getRandom().nextInt(32) == 0 ? 4 : 1;
		for (int i = 0; i < chicks; i++) {
			Chicken chick = EntityTypes.CHICKEN.create(level, EntitySpawnReason.TRIGGERED);
			if (chick == null) {
				return;
			}
			chick.setAge(-24000);
			chick.snapTo(egg.getX(), egg.getY(), egg.getZ(), egg.getYRot(), 0.0F);
			Optional.ofNullable(kind.get(DataComponents.CHICKEN_VARIANT)).ifPresent(chick::setVariant);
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
