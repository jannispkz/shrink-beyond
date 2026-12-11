package shrinkbeyond.interact;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.little.LittleBoat;
import shrinkbeyond.little.LittleCart;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinySize;

/**
 * Someone tiny can ride along in a normal boat or cart or on a horse and the like, but is far too small and light to
 * steer or drive it. Their own little boats and carts, and tiny animals, are theirs to drive.
 */
public final class Riding {
	private Riding() {
	}

	/** Who really steers, given who would by the game's rules. A big friend further back takes over from someone tiny. */
	@Nullable
	public static LivingEntity driver(Entity vehicle, @Nullable LivingEntity usual) {
		if (!(usual instanceof Player) || !TinySize.isTiny(usual) || vehicle instanceof LittleBoat || TinyAnimals.is(vehicle)) {
			return usual;
		}
		for (Entity passenger : vehicle.getPassengers()) {
			if (passenger instanceof Player player && !TinySize.isTiny(player)) {
				return player;
			}
		}
		return null;
	}

	/** The rider whose walking keys can get a standing cart going, or null for someone too light to. */
	@Nullable
	public static Entity pusher(AbstractMinecart cart) {
		Entity rider = cart.getFirstPassenger();
		return rider != null && TinySize.isTiny(rider) && !(cart instanceof LittleCart) ? null : rider;
	}

	/** How much of the usual push this body gives a normal cart, as little as two bodies of such sizes shove each other. */
	public static double weight(Entity pusher) {
		double scale = TinySize.scaleOf(pusher);
		return scale * scale;
	}
}
