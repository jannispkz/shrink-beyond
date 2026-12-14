package shrinkbeyond.giant;

import com.mojang.logging.LogUtils;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerSetSpawnEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.Sounds;
import shrinkbeyond.config.Limits;
import shrinkbeyond.depth.Journey;
import shrinkbeyond.depth.Trip;
import shrinkbeyond.mixin.ItemThrowerAccessor;
import shrinkbeyond.net.Network;

/**
 * The size after the biggest one the world has room for. Whoever grows that far stands on the world like on a ball, with
 * the sun and the moon within arm's reach. That is a world of its own with nothing in it but a picture of the planet,
 * painted from what was around the giant. A ball that small cannot be walked on, and it cannot hold on to them either:
 * one jump and they drift away from it, with nothing to push against. Getting smaller brings them back down to where
 * they grew. Whoever just keeps drifting meets a {@link BlackHole}.
 */
public final class Orbit {
	public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, ShrinkBeyond.id("orbit"));
	/** The height of the top of the planet. */
	public static final int FLOOR = 65;
	/** How many blocks of the real world one block is up here: as many as the giant is bigger than normal. */
	public static final double SCALE = GiantSize.COLOSSAL * 4.0;
	/** Growing to this size and shrinking back from it take this long, once the giant has arrived up here. */
	public static final int GROW_TICKS = 60;
	public static final int SHRINK_TICKS = 45;

	/** How far a stretched out arm reaches from the eyes. */
	private static final double REACH = 3.0;
	/** Getting this far off the planet is enough to float away. */
	private static final double PUSH_OFF = 0.3;
	private static final double HEARD_FROM = 192.0;
	/** How far from a giant things can float and still be part of what is around them. */
	private static final double AROUND = 128.0;
	/** Coming back down to the planet takes at most this long. */
	private static final int LONGEST_LANDING = 110;
	private static final int LOADED_CHUNKS = 8;
	private static final String STATE = "shrinkbeyond:orbit";
	private static final Logger LOGGER = LogUtils.getLogger();

	/** Giants whose planet is still being painted. */
	private static final Set<UUID> PAINTING = new HashSet<>();
	/** When each giant got here, to know how far they have grown. */
	private static final Map<UUID, Integer> ARRIVED = new HashMap<>();
	/** Who is on the way back down, and since when. */
	private static final Map<UUID, Integer> LANDING = new HashMap<>();
	/** The black holes that wait for those who drift. */
	private static final Map<UUID, BlackHole> HOLES = new HashMap<>();

	private Orbit() {
	}

	public static void register() {
		TickEvent.ServerTickEvent.Post.BUS.addListener(event -> List.copyOf(event.server().getPlayerList().getPlayers()).forEach(Orbit::tick));
		PlayerEvent.PlayerLoggedInEvent.BUS.addListener(event -> {
			if (event.getEntity() instanceof ServerPlayer player && isIn(player.level())) {
				resume(player);
			}
		});
		PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(event -> {
			PAINTING.remove(event.getEntity().getUUID());
			ARRIVED.remove(event.getEntity().getUUID());
			LANDING.remove(event.getEntity().getUUID());
			HOLES.remove(event.getEntity().getUUID());
		});
		// Commands and other mods can take someone down as well.
		PlayerEvent.PlayerChangedDimensionEvent.BUS.addListener(event -> {
			if (event.getFrom() == LEVEL && event.getEntity() instanceof ServerPlayer player && player.getPersistentData().contains(STATE)) {
				forget(player);
			}
		});
		LivingDeathEvent.BUS.addListener(Orbit::onDeath);
		PlayerSetSpawnEvent.BUS.addListener(event -> {
			if (event.getConfig() != null && event.getConfig().respawnData().dimension() == LEVEL) {
				return true;
			}
			return false;
		});
		ServerStoppedEvent.BUS.addListener(event -> {
			PAINTING.clear();
			ARRIVED.clear();
			LANDING.clear();
			HOLES.clear();
		});
	}

	public static boolean isIn(Level level) {
		return level.dimension() == LEVEL;
	}

	/** Whether there is one more size to grow into from here. Only the overworld is a planet. */
	public static boolean canEnter(ServerPlayer player) {
		return player.level().dimension() == Level.OVERWORLD
			&& GiantSize.scaleOf(player) >= GiantSize.COLOSSAL * 0.99
			&& Limits.canGrow(player)
			&& !GiantSize.isChanging(player)
			&& !player.isSpectator()
			&& !PAINTING.contains(player.getUUID())
			&& !Journey.isBusy(player);
	}

	/** Grows out of the world, as soon as the picture of it is painted. */
	/** Whether this player is on the way up already, while the planet is being painted. */
	public static boolean isLeaving(ServerPlayer player) {
		return PAINTING.contains(player.getUUID());
	}

	public static void enter(ServerPlayer player) {
		if (!canEnter(player) || player.level().getServer().getLevel(LEVEL) == null) {
			return;
		}
		PAINTING.add(player.getUUID());
		Vec3 origin = player.position();
		double radius = Bend.PLANET_RADIUS;
		player.level().playSound(null, origin.x, origin.y, origin.z, SoundEvents.PUFFER_FISH_BLOW_UP, SoundSource.PLAYERS, 4.0F, 0.4F);
		GlobeMap.paint(player.level(), origin, radius).whenCompleteAsync((picture, failure) -> {
			// Anything can have happened in the meantime.
			boolean stillWaiting = PAINTING.remove(player.getUUID());
			if (failure != null) {
				LOGGER.error("Could not paint the planet", failure);
			} else if (stillWaiting && !player.hasDisconnected() && canEnter(player)) {
				ascend(player, origin, radius, picture);
			}
		}, player.level().getServer());
	}

	private static void ascend(ServerPlayer player, Vec3 origin, double radius, byte[] picture) {
		CompoundTag state = new CompoundTag();
		state.putDouble("x", origin.x);
		state.putDouble("y", origin.y);
		state.putDouble("z", origin.z);
		state.putDouble("radius", radius);
		state.putFloat("yaw", player.getYRot());
		player.getPersistentData().put(STATE, state);
		ARRIVED.put(player.getUUID(), player.level().getServer().getTickCount());
		thud(player.level(), origin);

		// Nobody is taken along to space.
		player.ejectPassengers();
		// Giants do not fit through to other worlds, so on the way they are none.
		GiantSize.setScale(player, 1.0);
		player.resetFallDistance();
		Network.sendTo(player, new Network.Globe(picture));
		send(player, state, true);
		Journey.travel(player, player.level().getServer().getLevel(LEVEL), top(state), Trip.LEAP);
	}

	/** One size smaller: back down into the world the planet is a picture of. */
	public static void leave(ServerPlayer player) {
		if (!isIn(player.level()) || LANDING.containsKey(player.getUUID()) || !isGrown(player) || isPulled(player)) {
			return;
		}
		CompoundTag state = state(player);
		HOLES.remove(player.getUUID());
		LANDING.put(player.getUUID(), player.level().getServer().getTickCount());
		// Written down, for whoever leaves the game before they are down.
		state.putBoolean("landing", true);
		hover(player);
		send(player, state, false);
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PUFFER_FISH_BLOW_OUT, SoundSource.PLAYERS, 2.0F, 0.5F);
		// The world down there has to be back by the time they touch it.
		BlockPos origin = BlockPos.containing(origin(state));
		player.level().getServer().overworld().getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(origin), LOADED_CHUNKS);
	}

	/**
	 * Nobody loses their things up here either: whoever is beaten comes back down one size, alive. What kills no matter
	 * what still does.
	 */
	private static boolean onDeath(LivingDeathEvent event) {
		if (!(event.getEntity() instanceof ServerPlayer player) || !isIn(player.level())) {
			return false;
		}
		if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			// None of this waits for their next visit.
			LANDING.remove(player.getUUID());
			ARRIVED.remove(player.getUUID());
			HOLES.remove(player.getUUID());
			return false;
		}
		player.setHealth(6.0F);
		player.clearFire();
		player.level().playSound(null, player.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.5F, 1.5F);
		descend(player, GiantSize.COLOSSAL);
		return true;
	}

	private static void descend(ServerPlayer player, double scale) {
		if (!isIn(player.level())) {
			return;
		}
		ServerLevel ground = player.level().getServer().overworld();
		Vec3 spot = origin(state(player));
		forget(player);
		player.resetFallDistance();
		Journey.travel(player, ground, spot, scale > 1.0 ? Trip.LAND : Trip.SMALLER);
		GiantSize.setScale(player, scale);
		player.refreshDimensions();
		// The game would only tell the player how big they are a bit later.
		player.connection.send(new ClientboundUpdateAttributesPacket(player.getId(), player.getAttributes().getSyncableAttributes()));
		if (scale > 1.0) {
			// Something may have been built here in the meantime.
			GiantSize.findRoom(player, scale, Stomping.isBreaking(player))
				.filter(room -> !room.equals(player.position()))
				.ifPresent(room -> player.teleportTo(room.x, room.y, room.z));
			thud(ground, spot);
		}
	}

	public static void tick(ServerPlayer player) {
		if (!isIn(player.level()) || !player.isAlive() || player.isSpectator() || Journey.isBusy(player)) {
			return;
		}
		CompoundTag state = state(player);
		Vec3 top = top(state);
		int now = player.level().getServer().getTickCount();
		Integer landing = LANDING.get(player.getUUID());
		if (landing != null) {
			// Small enough again, and back where they stood.
			if (now - landing > LONGEST_LANDING || now - landing >= SHRINK_TICKS && player.position().distanceTo(top) < 0.2) {
				descend(player, GiantSize.COLOSSAL);
			}
			return;
		}
		if (state.getBooleanOr("drifting", false)) {
			if (!player.getAbilities().flying || !player.getAbilities().mayfly) {
				hover(player);
			}
			BlackHole hole = HOLES.computeIfAbsent(player.getUUID(), id -> new BlackHole(now));
			if (hole.isPulling()) {
				// What drifts around them is drawn in too.
				around(player).forEach(entity -> entity.setDeltaMovement(entity.getDeltaMovement().add(hole.way().scale(0.02))));
			}
			switch (hole.tick(now, player.getViewVector(1.0F), player.getYRot())) {
				case LIGHT -> {
					Network.sendTo(player, new Network.Hole(hole.way().x, hole.way().y, hole.way().z, false));
					Sounds.tell(player, SoundEvents.PORTAL_AMBIENT, SoundSource.PLAYERS, 1.0F, 0.5F);
				}
				case PULL -> {
					Network.sendTo(player, new Network.Hole(hole.way().x, hole.way().y, hole.way().z, true));
					Sounds.tell(player, SoundEvents.PORTAL_TRIGGER, SoundSource.PLAYERS, 1.0F, 0.7F);
					// The world down there has to be there by the time they fall into it.
					BlockPos below = BlockPos.containing(origin(state));
					player.level().getServer().overworld().getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(below), LOADED_CHUNKS);
				}
				case SWALLOW -> {
					swallow(player);
					return;
				}
				case NOTHING -> {
				}
			}
		} else if (player.getY() > FLOOR + PUSH_OFF && isGrown(player)) {
			pushOff(player, state);
		} else if (player.position().subtract(top).horizontalDistance() > 0.75 || player.getY() < FLOOR - 0.5) {
			// The planet is too small to walk anywhere on it.
			player.connection.teleport(top.x, top.y, top.z, player.getYRot(), player.getXRot());
		}
	}

	private static void pushOff(ServerPlayer player, CompoundTag state) {
		state.putBoolean("drifting", true);
		hover(player);
		send(player, state, false);
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 1.5F, 0.5F);
		// Down there, the giant takes off.
		Vec3 origin = origin(state);
		FarSight.leave(new Network.Titan(player.getUUID(), origin.x, origin.y, origin.z, player.getYRot(), (float) SCALE, Network.Titan.JUMPED));
		thud(player.level().getServer().overworld(), origin);
	}

	private static boolean isPulled(ServerPlayer player) {
		BlackHole hole = HOLES.get(player.getUUID());
		return hole != null && hole.isPulling();
	}

	/** Everything that floats near them, apart from other players and what is theirs. */
	private static List<Entity> around(ServerPlayer player) {
		return player.level().getEntities(player, player.getBoundingBox().inflate(AROUND), entity -> !(entity instanceof Player) && !isSomeoneElses(entity, player));
	}

	/** Whether another player threw or tamed this, or is closer to it. */
	public static boolean isSomeoneElses(Entity entity, ServerPlayer player) {
		if (entity instanceof ItemEntity item && ((ItemThrowerAccessor) item).shrinkbeyond$thrower() != null) {
			return !((ItemThrowerAccessor) item).shrinkbeyond$thrower().matches(player);
		}
		if (entity instanceof TraceableEntity thrown && thrown.getOwner() instanceof Player owner) {
			return owner != player;
		}
		if (entity instanceof OwnableEntity tamed && tamed.getOwnerReference() != null) {
			return !tamed.getOwnerReference().matches(player);
		}
		double near = entity.distanceToSqr(player);
		return player.level().players().stream().anyMatch(other -> other != player && !other.isSpectator() && entity.distanceToSqr(other) < near);
	}

	/**
	 * Through the black hole: back home, and normal again. What drifted around them is gone for good, and the sun and
	 * the moon are back in the sky.
	 */
	private static void swallow(ServerPlayer player) {
		Vec3 origin = origin(state(player));
		around(player).forEach(Entity::discard);
		SkyBodies.bringBack(player.level().getServer());
		forget(player);
		Journey.fallHome(player, player.level().getServer().overworld(), origin);
	}

	private static void hover(ServerPlayer player) {
		player.getAbilities().mayfly = true;
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
	}

	/** Whether this giant has finished growing since they got here. */
	private static boolean isGrown(ServerPlayer player) {
		return player.level().getServer().getTickCount() - ARRIVED.getOrDefault(player.getUUID(), -10000) > GROW_TICKS + 20;
	}

	/** Everything that only goes for someone up here. */
	private static void forget(ServerPlayer player) {
		LANDING.remove(player.getUUID());
		ARRIVED.remove(player.getUUID());
		HOLES.remove(player.getUUID());
		player.getAbilities().flying = false;
		player.gameMode.getGameModeForPlayer().updatePlayerAbilities(player.getAbilities());
		player.onUpdateAbilities();
		player.getPersistentData().remove(STATE);
	}

	/** Logging back in while up there. */
	private static void resume(ServerPlayer player) {
		CompoundTag state = state(player);
		// They were nearly down.
		if (state.getBooleanOr("landing", false)) {
			descend(player, GiantSize.COLOSSAL);
			return;
		}
		if (state.getBooleanOr("drifting", false)) {
			hover(player);
		}
		GlobeMap.paint(player.level().getServer().overworld(), origin(state), state.getDoubleOr("radius", 0.0)).thenAcceptAsync(picture -> {
			if (!player.hasDisconnected() && isIn(player.level())) {
				Network.sendTo(player, new Network.Globe(picture));
				send(player, state(player), false);
			}
		}, player.level().getServer());
	}

	/** What is known about someone up here. Whoever got here some other way belongs to the spawn point. */
	private static CompoundTag state(ServerPlayer player) {
		CompoundTag data = player.getPersistentData();
		if (!data.contains(STATE)) {
			BlockPos spawn = player.level().getServer().overworld().getRespawnData().pos();
			CompoundTag state = new CompoundTag();
			state.putDouble("x", spawn.getX() + 0.5);
			state.putDouble("y", spawn.getY());
			state.putDouble("z", spawn.getZ() + 0.5);
			data.put(STATE, state);
		}
		CompoundTag state = data.getCompoundOrEmpty(STATE);
		// Whoever was up here before planets had a size.
		if (state.getDoubleOr("radius", 0.0) < 1.0) {
			state.putDouble("radius", Bend.PLANET_RADIUS);
		}
		return state;
	}

	/** Where in the real world they grew. */
	private static Vec3 origin(CompoundTag state) {
		return new Vec3(state.getDoubleOr("x", 0.0), state.getDoubleOr("y", 0.0), state.getDoubleOr("z", 0.0));
	}

	/** The top of the planet up here, which is that same spot. Two giants who grew close to each other end up close to each other. */
	private static Vec3 top(CompoundTag state) {
		return new Vec3(state.getDoubleOr("x", 0.0) / SCALE, FLOOR, state.getDoubleOr("z", 0.0) / SCALE);
	}

	private static void send(ServerPlayer player, CompoundTag state, boolean arriving) {
		Vec3 top = top(state);
		int mode = LANDING.containsKey(player.getUUID()) ? Network.Space.LANDING : state.getBooleanOr("drifting", false) ? Network.Space.DRIFTING : Network.Space.STANDING;
		Network.sendTo(player, new Network.Space(top.x, top.z, (float) state.getDoubleOr("radius", 0.0), state.getFloatOr("yaw", 0.0F), mode, arriving));
	}

	/**
	 * How everyone down on the world sees this giant: standing where they grew, taller than anything. Null for whoever
	 * is not up here, or has floated away.
	 */
	@Nullable
	static Network.Titan seenFromBelow(ServerPlayer player) {
		if (!isIn(player.level()) || !player.isAlive() || player.isSpectator() || !player.getPersistentData().contains(STATE)) {
			return null;
		}
		CompoundTag state = state(player);
		if (state.getBooleanOr("drifting", false) && !LANDING.containsKey(player.getUUID())) {
			return null;
		}
		int now = player.level().getServer().getTickCount();
		Integer landing = LANDING.get(player.getUUID());
		double grown = landing != null
			? 1.0 - Math.clamp((double) (now - landing) / SHRINK_TICKS, 0.0, 1.0)
			: Math.clamp((double) (now - ARRIVED.getOrDefault(player.getUUID(), -10000) - 10) / GROW_TICKS, 0.0, 1.0);
		Vec3 origin = origin(state);
		float scale = (float) (GiantSize.COLOSSAL * Math.pow(SCALE / GiantSize.COLOSSAL, grown));
		return new Network.Titan(player.getUUID(), origin.x, origin.y, origin.z, player.getYRot(), scale, Network.Titan.STANDING);
	}

	/** The ground shakes for everyone near where something that big takes off or comes down. */
	private static void thud(ServerLevel level, Vec3 spot) {
		level.playSound(null, spot.x, spot.y, spot.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 6.0F, 0.4F);
		for (ServerPlayer player : level.players()) {
			double near = 1.0 - player.position().distanceTo(spot) / HEARD_FROM;
			if (near > 0.0) {
				Network.sendTo(player, new Network.Shake((float) (1.5 * near)));
			}
		}
	}

	/** The middle of a planet with this radius whose top is at this spot. */
	public static Vec3 middle(double x, double z, double radius) {
		return new Vec3(x, FLOOR - radius, z);
	}

	/**
	 * Where the sun or the moon hangs for a giant who stands on top of the planet at this spot, facing this way: a little
	 * ahead and to one side, where an arm can reach.
	 */
	public static Vec3 bodySpot(Vec3 top, float yaw, boolean sun) {
		Vec3 ahead = Vec3.directionFromRotation(0.0F, yaw);
		Vec3 right = Vec3.directionFromRotation(0.0F, yaw + 90.0F);
		return sun
			? top.add(ahead.scale(1.3)).add(right.scale(0.9)).add(0.0, 1.95, 0.0)
			: top.add(ahead.scale(1.2)).add(right.scale(-0.95)).add(0.0, 1.35, 0.0);
	}

	/** How wide the sun or the moon is up here. They are as big as they are once someone puts them down in the world. */
	public static double bodyWidth(boolean sun) {
		return (SkyBlock.radius(sun) * 2.0 + 1.0) / SCALE;
	}

	/** Whether a punch thrown this way lands on the sun or moon at that spot. */
	public static boolean isInReach(Vec3 eyes, Vec3 look, Vec3 body, boolean sun) {
		double width = bodyWidth(sun) + 0.3;
		AABB box = AABB.ofSize(body, width, width, width);
		return box.contains(eyes) || box.clip(eyes, eyes.add(look.scale(REACH))).isPresent();
	}

	/** Where the sun or moon is, when this player is close enough to punch it. */
	static Optional<Vec3> punchable(ServerPlayer player, boolean sun) {
		if (!isIn(player.level()) || !isGrown(player) || LANDING.containsKey(player.getUUID())) {
			return Optional.empty();
		}
		CompoundTag state = state(player);
		Vec3 body = bodySpot(top(state), state.getFloatOr("yaw", 0.0F), sun);
		return Optional.of(body).filter(spot -> isInReach(player.getEyePosition(), player.getViewVector(1.0F), spot, sun));
	}
}
