package shrinkbeyond.size;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Experience that comes out of something tiny is tiny itself. It is worth what it says either way. */
public final class TinyOrbs {
	/** How many times less than a normal one a tiny creature is worth: the little that there is in it. */
	private static final int LESS = 5;

	/** Every orb can be a tiny one. */
	public interface Orb {
		boolean shrinkbeyond$isTiny();

		void shrinkbeyond$shrink();
	}

	private TinyOrbs() {
	}

	public static boolean is(Entity entity) {
		return entity instanceof ExperienceOrb && ((Orb) entity).shrinkbeyond$isTiny();
	}

	/** What {@link ExperienceOrb#award} does, in tiny. */
	public static void award(ServerLevel level, Vec3 at, int amount) {
		while (amount > 0) {
			int value = ExperienceOrb.getExperienceValue(amount);
			amount -= value;
			level.addFreshEntity(create(level, at, value));
		}
	}

	public static ExperienceOrb create(ServerLevel level, Vec3 at, int value) {
		ExperienceOrb orb = new ExperienceOrb(level, at.x, at.y, at.z, value);
		((Orb) orb).shrinkbeyond$shrink();
		orb.setPos(at);
		return orb;
	}

	/** What someone who died leaves behind. */
	public static void drop(LivingEntity from, ServerLevel level, Vec3 at, int amount) {
		if (TinyAnimals.is(from)) {
			award(level, at, share(amount));
		} else if (TinySize.isTiny(from)) {
			award(level, at, amount);
		} else {
			ExperienceOrb.award(level, at, amount);
		}
	}

	/** What is left of this for something tiny, which is never nothing. */
	public static int share(int amount) {
		return amount <= 0 ? 0 : Math.max(1, amount / LESS);
	}
}
