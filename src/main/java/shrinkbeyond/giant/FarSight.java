package shrinkbeyond.giant;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import shrinkbeyond.net.Network;

/**
 * The biggest giants are taller than the clouds, but the game only shows players who are close by, and those who outgrew
 * the world are not even in it any more. So everyone is told where they are, and draws them from as far away as a
 * mountain can be seen.
 */
public final class FarSight {
	private static final int EVERY = 2;
	/** The radius that gets a picture of the land reaching further than the giant's horizon. */
	public static final double FAR_LAND = 220.0;
	/** Walking this far from the middle of the picture, they get a new one. */
	public static final double REPAINT = 160.0;

	private static final Set<UUID> SHOWN = new HashSet<>();
	/** The middle of the picture of the land that each of the biggest has. */
	private static final Map<UUID, Vec3> PAINTED = new HashMap<>();

	private FarSight() {
	}

	public static void register() {
		MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent.Post event) -> {
			if (event.getServer().getTickCount() % EVERY != 0) {
				return;
			}
			for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
				boolean walking = GiantSize.isColossal(player) && player.isAlive() && !player.isSpectator() && player.level().dimension() == Level.OVERWORLD;
				if (walking) {
					paintAround(player);
				} else {
					PAINTED.remove(player.getUUID());
				}
				Network.Titan seen = walking
					? new Network.Titan(player.getUUID(), player.getX(), player.getY(), player.getZ(), player.yBodyRot, (float) GiantSize.scaleOf(player), Network.Titan.STANDING)
					: Orbit.seenFromBelow(player);
				if (seen != null) {
					SHOWN.add(player.getUUID());
					Network.sendToAll(seen);
				} else {
					hide(player.getUUID());
				}
			}
		});
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
			hide(event.getEntity().getUUID());
			PAINTED.remove(event.getEntity().getUUID());
		});
		MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
			SHOWN.clear();
			PAINTED.clear();
		});
	}

	/** Where the loaded land ends, a picture of what lies beyond carries on. */
	private static void paintAround(ServerPlayer player) {
		Vec3 middle = PAINTED.get(player.getUUID());
		if (middle != null && middle.subtract(player.position()).horizontalDistance() < REPAINT) {
			return;
		}
		Vec3 here = player.position();
		PAINTED.put(player.getUUID(), here);
		GlobeMap.paint(player.serverLevel(), here, FAR_LAND).thenAcceptAsync(picture -> {
			if (!player.hasDisconnected()) {
				Network.sendTo(player, new Network.FarLand(here.x, here.z, picture));
			}
		}, player.server);
	}

	private static void hide(UUID id) {
		if (SHOWN.remove(id)) {
			Network.sendToAll(new Network.Titan(id, 0.0, 0.0, 0.0, 0.0F, 1.0F, Network.Titan.GONE));
		}
	}

	/** Whoever jumps off the world is seen going up for a while, and then no more. */
	static void leave(Network.Titan jumped) {
		SHOWN.remove(jumped.id());
		Network.sendToAll(jumped);
	}
}
