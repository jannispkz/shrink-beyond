package shrinkbeyond.giant;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;

/**
 * Up in space there is no gravity, and no air to slow anything down: what is dropped or thrown keeps going the way it
 * went, until someone catches it or a black hole gets it.
 */
public final class Weightless {
	/** How much higher than where they look the game tosses what a player drops. */
	private static final double TOSS = 0.1;

	private Weightless() {
	}

	public static void register() {
		MinecraftForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
			Entity entity = event.getEntity();
			if (!Orbit.isIn(event.getLevel()) || entity instanceof Player) {
				return;
			}
			entity.setNoGravity(true);
			// Dropped things go where the player looks, not up and over.
			if (!event.getLevel().isClientSide && entity instanceof ItemEntity item && item.getOwner() != null && item.getAge() == 0) {
				item.setDeltaMovement(item.getDeltaMovement().add(0.0, -TOSS, 0.0));
			}
		});
		MinecraftForge.EVENT_BUS.addListener((TickEvent.LevelTickEvent.Post event) -> {
			if (event.level instanceof ServerLevel level && Orbit.isIn(level)) {
				level.getAllEntities().forEach(Weightless::keepGoing);
			}
		});
	}

	/** Undoes the bit of slowing down the game did this tick. */
	public static void keepGoing(Entity entity) {
		double slowed = entity instanceof ItemEntity || entity instanceof ExperienceOrb ? 0.98 : entity instanceof Projectile ? 0.99 : 1.0;
		if (slowed < 1.0) {
			entity.setDeltaMovement(entity.getDeltaMovement().scale(1.0 / slowed));
		}
	}
}
