package shrinkbeyond.interact;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.boat.ChestRaft;
import net.minecraft.world.entity.vehicle.boat.Raft;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.little.LittleBoat;
import shrinkbeyond.little.LittleCart;
import shrinkbeyond.little.RollingCart;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinySize;

/**
 * Someone tiny can ride along in a normal boat or cart or on a horse and the like, but is far too small and light to
 * steer or drive it. Their own little boats and carts, and tiny animals, are theirs to drive.
 */
public final class Riding {
	/** The height of the edge of a normal boat and of a normal cart. */
	private static final double BOAT_EDGE = 0.5625;
	private static final double CART_EDGE = 0.6875;

	private Riding() {
	}

	/**
	 * Someone tiny in the usual seat would be lost at the bottom of a boat or cart, with water or planks all around them.
	 * They sit on its edge instead, and see where they are going.
	 *
	 * @param usual where the game would seat them, from the middle of the vehicle
	 */
	public static Vec3 seat(Entity vehicle, Entity rider, Vec3 usual) {
		if (!TinySize.isTiny(rider)) {
			return usual;
		}
		Vec3 edge;
		// A raft is flat, with nothing to see over.
		if (vehicle instanceof AbstractBoat && !(vehicle instanceof LittleBoat || vehicle instanceof Raft || vehicle instanceof ChestRaft)) {
			// On the bow, and side by side when there are two of them.
			long before = vehicle.getPassengers().stream().takeWhile(passenger -> passenger != rider).filter(TinySize::isTiny).count();
			edge = new Vec3(before * 0.25, BOAT_EDGE, 0.9).yRot(-vehicle.getYRot() * Mth.DEG_TO_RAD);
		} else if (vehicle instanceof AbstractMinecart && !(vehicle instanceof LittleCart)) {
			// Half a block from the middle is on the edge whichever way the cart is turned.
			Vec3 way = vehicle.getDeltaMovement();
			Direction front = way.horizontalDistanceSqr() > 1.0E-4 ? Direction.getApproximateNearest(way.x, 0.0, way.z) : Direction.fromYRot(vehicle.getYRot());
			edge = new Vec3(front.getStepX() * 0.5, CART_EDGE, front.getStepZ() * 0.5);
		} else {
			return usual;
		}
		return edge.add(rider.getVehicleAttachmentPoint(vehicle));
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
		return rider != null && TinySize.isTiny(rider) && !(cart instanceof LittleCart || cart instanceof RollingCart) ? null : rider;
	}

	/** How much of the usual push this body gives a normal cart, as little as two bodies of such sizes shove each other. */
	public static double weight(Entity pusher) {
		double scale = TinySize.scaleOf(pusher);
		return scale * scale;
	}
}
