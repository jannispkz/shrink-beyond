package shrinkbeyond.interact;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.listener.Priority;
import shrinkbeyond.giant.Orbit;

/**
 * Whoever sits on a shoulder goes through portals with their friend. The game drops every rider on the way out of a
 * world, so they are noted here and brought along once the friend has arrived.
 */
public final class ShoulderTravel {
	private static final List<Trip> TRIPS = new ArrayList<>();

	/** The carrier's body and world as they set off. Coming back from the End gives them a new body. */
	private record Trip(ServerPlayer rider, ServerPlayer carrier, ServerPlayer before, ServerLevel from) {
	}

	private ShoulderTravel() {
	}

	static void register() {
		// After everything that may stop the trip.
		EntityTravelToDimensionEvent.BUS.addListener(Priority.LOWEST, event -> {
			// Nobody is taken along to space.
			if (event.getEntity() instanceof ServerPlayer carrier && event.getDimension() != carrier.level().dimension()
				&& event.getDimension() != Orbit.LEVEL) {
				setOff(carrier);
			}
		});
		// Both the game's new body after the End and someone leaving.
		PlayerEvent.Clone.BUS.addListener(event -> {
			if (event.getOriginal() instanceof ServerPlayer old && event.getEntity() instanceof ServerPlayer now) {
				TRIPS.replaceAll(trip -> new Trip(trip.rider == old ? now : trip.rider, trip.carrier == old ? now : trip.carrier, trip.before, trip.from));
			}
		});
		PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(event ->
			TRIPS.removeIf(trip -> trip.rider == event.getEntity() || trip.carrier == event.getEntity()));
		TickEvent.ServerTickEvent.Post.BUS.addListener(event -> arrive());
	}

	/** Called before the carrier leaves, while the rider is still up there. */
	public static void setOff(ServerPlayer carrier) {
		if (carrier.getFirstPassenger() instanceof ServerPlayer rider) {
			TRIPS.removeIf(trip -> trip.rider == rider);
			TRIPS.add(new Trip(rider, carrier, carrier, carrier.level()));
		}
	}

	private static void arrive() {
		for (Trip trip : List.copyOf(TRIPS)) {
			ServerPlayer carrier = trip.carrier;
			ServerPlayer rider = trip.rider;
			// Still watching the end of the story, which takes a while.
			if (carrier.isRemoved() || rider.isRemoved()) {
				continue;
			}
			TRIPS.remove(trip);
			if ((carrier != trip.before || carrier.level() != trip.from) && Carrying.canCarry(carrier, rider) && !carrier.isVehicle()) {
				rider.stopRiding();
				rider.teleport(new TeleportTransition(carrier.level(), carrier.position(), Vec3.ZERO, rider.getYRot(), rider.getXRot(), TeleportTransition.DO_NOTHING));
				// Otherwise hopping off inside the portal would send them straight back.
				rider.setPortalCooldown();
				rider.startRiding(carrier, true, true);
			}
		}
	}
}
