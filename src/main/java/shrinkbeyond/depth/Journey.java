package shrinkbeyond.depth;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.Result;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingBreatheEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.PlayerSetSpawnEvent;
import net.minecraftforge.event.level.BlockEvent;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.config.Limits;
import shrinkbeyond.config.Settings;
import shrinkbeyond.interact.Hideouts;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.car.ToyCar;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.giant.Orbit;
import shrinkbeyond.net.Network;
import shrinkbeyond.size.TinySize;

/** Moves players one size down or up, through the worlds in {@link Depth}. */
public final class Journey {
	private static final String WAY_BACK = "shrinkbeyond:way_back";
	private static final String REAL_WORLD = "real";
	private static final String OLD_WORLD = "CRUMBS";
	private static final Identifier MODIFIER = ShrinkBeyond.id("depth");
	private static final int LONGEST_LOADING = 200;
	/** Whoever gets smaller this close to where a friend did, ends up next to them. */
	private static final double TOGETHER = 96.0;
	/** The same for specks in the real world, where a block is a long way. */
	private static final double TOGETHER_AS_SPECKS = 6.0;
	/** Specks this close to each other can still see each other after they got smaller. */
	private static final double IN_SIGHT = 0.1;
	/** Further apart than this in the gap, two who stood that close did not end up near each other after all. */
	private static final double APART = TOGETHER + GapGenerator.PIXEL;
	private static final float DARKEST = 0.04F;
	private static final int LOADED_CHUNKS = 5;
	private static final int LOADING_INTERVAL = 40;
	/** Everyone who falls this far down the gap ends up among the microbes. */
	private static final double END_OF_GAP = -40.0;

	/** Players who cannot see the world they travelled to yet. */
	private static final Map<UUID, Arrival> ARRIVING = new HashMap<>();

	private record Arrival(@Nullable Component hint, int giveUpAt) {
	}

	private Journey() {
	}

	public static void register() {
		TickEvent.ServerTickEvent.Post.BUS.addListener(event -> {
			giveUpWaiting(event.server());
			for (ServerPlayer player : List.copyOf(event.server().getPlayerList().getPlayers())) {
				Limits.tick(player);
				Depth depth = Depth.of(player.level());
				if (depth != null && !isBusy(player)) {
					tick(player, depth);
				} else if (depth == null && TinySize.isSpeck(player) && player.onGround() && player.tickCount % LOADING_INTERVAL == 0) {
					prepare(player, true);
				}
			}
		});
		PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(event -> ARRIVING.remove(event.getEntity().getUUID()));
		PlayerEvent.PlayerLoggedInEvent.BUS.addListener(event -> {
			applyWeight(event.getEntity());
			leaveCrumbs((ServerPlayer) event.getEntity());
			Trophies.kept((ServerPlayer) event.getEntity());
			recallPlaceAbove((ServerPlayer) event.getEntity());
		});
		PlayerEvent.PlayerChangedDimensionEvent.BUS.addListener(event -> {
			applyWeight(event.getEntity());
			recallPlaceAbove((ServerPlayer) event.getEntity());
		});
		PlayerEvent.PlayerRespawnEvent.BUS.addListener(event -> applyWeight(event.getEntity()));
		LivingDeathEvent.BUS.addListener(Journey::onDeath);

		BlockEvent.BreakEvent.BUS.addListener(event -> {
			if (!mayBuild(event.getPlayer())) {
				event.setResult(Result.DENY);
			}
		});
		PlayerInteractEvent.RightClickBlock.BUS.addListener(event -> {
			if (!mayBuild(event.getEntity())) {
				return true;
			}
			return false;
		});
		// Waking up down there after dying would be confusing.
		PlayerSetSpawnEvent.BUS.addListener(event -> {
			if (event.getConfig() != null && Depth.of(event.getConfig().respawnData().dimension()) != null) {
				return true;
			}
			return false;
		});
		LivingBreatheEvent.BUS.addListener(event -> {
			if (Depth.of(event.getEntity().level()) == Depth.MICROBES) {
				event.setCanBreathe(true);
				event.setCanRefillAir(true);
			}
		});
	}

	private static boolean mayBuild(Player player) {
		// The gap can be made of real ores and diamonds, but each block of them is a lot less than a pixel.
		return Depth.of(player.level()) != Depth.GAP || player.isCreative();
	}

	private static void tick(ServerPlayer player, Depth depth) {
		// The way back never leads to the middle of a fall.
		if (player.onGround() || player.isInWater() || depth == Depth.INSIDE) {
			remember(player, depth.name());
		}
		switch (depth) {
			case GAP -> {
				if (player.getY() < GapGenerator.SURFACE - 10) {
					prepare(player, true);
				}
				if (player.getY() < END_OF_GAP) {
					enter(player, Depth.MICROBES);
				}
			}
			case MICROBES -> {
				// Somebody dug through the floor.
				if (player.getY() < player.level().getMinY() - 5) {
					enter(player, Depth.ATOMS);
				}
			}
			case ATOMS -> keepFalling(player, 96.0, 288.0);
			case INSIDE -> keepFalling(player, 48.0, 208.0);
			case STRINGS -> keepFalling(player, 96.0, 288.0);
			case MARBLES, FOAM, NUMBERS -> {
				if (player.getY() < player.level().getMinY() - 5) {
					enter(player, depth.smaller());
				}
			}
			case WHITE -> {
				Homecoming.prepare(player);
				if (player.getY() < WhiteGenerator.HOME) {
					Homecoming.start(player);
				}
			}
		}
	}

	/** These worlds look the same a bit further up or down, so nobody notices when they are moved back to the middle. */
	private static void keepFalling(ServerPlayer player, double lowest, double highest) {
		double step = Ball.SPACING * Ball.LAYERS;
		if (player.getY() < lowest || player.getY() > highest) {
			double y = player.getY() + (player.getY() < lowest ? step : -step);
			player.connection.teleport(new PositionMoveRotation(new Vec3(0.0, y - player.getY(), 0.0), Vec3.ZERO, 0.0F, 0.0F), Relative.ALL);
		}
	}

	/** Whether this player is between two sizes right now. */
	public static boolean isBusy(ServerPlayer player) {
		return ARRIVING.containsKey(player.getUUID()) || TinySize.isChanging(player) || !player.isAlive();
	}

	public static void smaller(ServerPlayer player) {
		if (isBusy(player)) {
			return;
		}
		if (Orbit.isIn(player.level())) {
			Orbit.leave(player);
			return;
		}
		if (GiantSize.isGiant(player)) {
			GiantSize.shrink(player);
			return;
		}
		if (!Limits.canShrink(player)) {
			player.sendOverlayMessage(Component.translatable("message.shrinkbeyond.smallest"));
			return;
		}
		Depth depth = Depth.of(player.level());
		if (depth == null && !TinySize.isSpeck(player)) {
			if (TinySize.isTiny(player) && !Settings.ofServer().isTooSmall(0.0)) {
				player.sendOverlayMessage(hint(Depth.GAP));
			}
			TinySize.shrink(player);
		} else if (depth == null) {
			remember(player, REAL_WORLD);
			enter(player, Depth.GAP);
		} else if (depth.smaller() != null) {
			enter(player, depth.smaller());
		} else {
			player.sendOverlayMessage(Component.translatable("message.shrinkbeyond.smallest"));
		}
	}

	/** Returns false when there is no room to be bigger here, and no bursting out either. */
	public static boolean bigger(ServerPlayer player) {
		// Whoever stands on the planet is as big as it gets.
		if (isBusy(player) || Orbit.isIn(player.level())) {
			return true;
		}
		Depth depth = Depth.of(player.level());
		if (depth == null) {
			// Someone tiny inside a container bursts it on the way up, but only if they then have room.
			BlockPos in = TinySize.isTiny(player) && !TinySize.isSpeck(player) ? Hideouts.burstBy(player) : null;
			if (in != null) {
				if (!TinySize.canGrow(player, in)) {
					return false;
				}
				Hideouts.burst(player, in);
			}
			return TinySize.isTiny(player) ? TinySize.grow(player) : GiantSize.grow(player);
		}
		goBackTo(player, depth.bigger());
		return true;
	}

	/** Whether {@link #bigger} has the room for someone tiny to grow where they are. */
	public static boolean hasRoomToGrow(ServerPlayer player) {
		if (isBusy(player)) {
			return true;
		}
		BlockPos in = TinySize.isSpeck(player) ? null : Hideouts.burstBy(player);
		return TinySize.canGrow(player, in);
	}

	/** Loads the world the player is about to go to, so that it is there as soon as they need it. */
	public static void prepare(ServerPlayer player, boolean smaller) {
		Depth depth = Depth.of(player.level());
		Depth next = smaller ? depth == null ? Depth.GAP : depth.smaller() : depth == null ? null : depth.bigger();
		if (isBusy(player) || depth == null && !(smaller && TinySize.isSpeck(player)) || smaller && (next == null || !Limits.canShrink(player))) {
			return;
		}
		CompoundTag saved = player.getPersistentData().getCompoundOrEmpty(WAY_BACK).getCompoundOrEmpty(name(next));
		ServerLevel level = smaller ? next.get(player.level().getServer()) : level(player, saved);
		if (level != null) {
			BlockPos spot = BlockPos.containing(!smaller ? spot(saved) : next == Depth.GAP ? Arrivals.abovePixel(level, player) : player.position());
			level.getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(spot), LOADED_CHUNKS);
		}
	}

	public static void enter(ServerPlayer player, Depth depth) {
		ServerLevel level = depth.get(player.level().getServer());
		Vec3 friend = spotOfFriend(player, depth);
		Vec3 spot = friend == null ? Arrivals.find(level, depth, player) : friend;
		TinySize.setScale(player, 1.0);
		travel(player, level, spot, Trip.SMALLER);
		remember(player, depth.name());
	}

	/** Two steps away from each other become miles down there, so friends would never meet again. */
	@Nullable
	private static Vec3 spotOfFriend(ServerPlayer player, Depth depth) {
		double together = depth == Depth.GAP ? TOGETHER_AS_SPECKS : TOGETHER;
		for (ServerPlayer friend : player.level().getServer().getPlayerList().getPlayers()) {
			Depth now = Depth.of(friend.level());
			if (friend == player || now == null || now.compareTo(depth) < 0) {
				continue;
			}
			CompoundTag spots = friend.getPersistentData().getCompoundOrEmpty(WAY_BACK);
			CompoundTag before = spots.getCompoundOrEmpty(name(depth.bigger()));
			boolean sameLevel = before.getStringOr("level", "").equals(player.level().dimension().identifier().toString());
			double distance = spot(before).subtract(player.position()).horizontalDistance();
			if (!sameLevel || !spots.contains(depth.name()) || distance >= together) {
				continue;
			}
			Vec3 there = spot(spots.getCompoundOrEmpty(depth.name()));
			// Right next to each other they usually land that way by themselves. Not on two different materials.
			if (depth != Depth.GAP || distance > IN_SIGHT
				|| Arrivals.abovePixel(depth.get(player.level().getServer()), player).subtract(there).horizontalDistance() > APART) {
				return beside(player, depth, there);
			}
		}
		return null;
	}

	private static Vec3 beside(ServerPlayer player, Depth depth, Vec3 friend) {
		ServerLevel level = depth.get(player.level().getServer());
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			Vec3 spot = friend.relative(direction, 1.5);
			AABB space = player.getDefaultDimensions(Pose.STANDING).makeBoundingBox(spot).deflate(0.05);
			boolean safe = depth == Depth.MICROBES || depth == Depth.INSIDE || !level.noCollision(space.move(0.0, -1.0, 0.0));
			if (safe && level.noCollision(space)) {
				return spot;
			}
		}
		return friend;
	}

	static Vec3 spot(CompoundTag saved) {
		return new Vec3(saved.getDoubleOr("x", 0.0), saved.getDoubleOr("y", 0.0), saved.getDoubleOr("z", 0.0));
	}

	/** Where this player left the real world, with the name of the world. Empty when they never did. */
	static CompoundTag realSpot(ServerPlayer player) {
		return player.getPersistentData().getCompoundOrEmpty(WAY_BACK).getCompoundOrEmpty(REAL_WORLD);
	}

	@Nullable
	static ServerLevel level(ServerPlayer player, CompoundTag saved) {
		return saved.contains("level") ? player.level().getServer().getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(saved.getStringOr("level", "")))) : null;
	}

	/** There used to be another small world. Whoever logged out there is now at the same spot of the real world, probably inside a wall. */
	private static void leaveCrumbs(ServerPlayer player) {
		CompoundTag all = player.getPersistentData().getCompoundOrEmpty(WAY_BACK);
		boolean lost = all.contains(OLD_WORLD) && spot(all.getCompoundOrEmpty(OLD_WORLD)).distanceToSqr(player.position()) < 4.0;
		all.remove(OLD_WORLD);
		if (lost) {
			goBackTo(player, null);
		}
	}

	/** All the way back up to where they left the real world. */
	public static void comeBack(ServerPlayer player) {
		goBackTo(player, null);
	}

	/** Back to where the player was before they got smaller. Null is the real world. */
	private static void goBackTo(ServerPlayer player, @Nullable Depth depth) {
		CompoundTag saved = player.getPersistentData().getCompoundOrEmpty(WAY_BACK).getCompoundOrEmpty(name(depth));
		ServerLevel level = level(player, saved);
		TinySize.setScale(player, depth == null ? TinySize.SPECK_SCALE : 1.0);
		if (level == null) {
			ServerLevel overworld = player.level().getServer().overworld();
			BlockPos spawn = overworld.getRespawnData().pos();
			travel(player, overworld, Vec3.atBottomCenterOf(player.adjustSpawnLocation(overworld, spawn)), Trip.BIGGER);
			return;
		}
		Vec3 spot = Depth.of(player.level()) == Depth.GAP ? Arrivals.aboveGap(player, level, spot(saved)) : spot(saved);
		// Somebody may have filled the spot while the player was down there.
		travel(player, level, Arrivals.free(player, level, spot, depth == null ? TinySize.SPECK_SCALE : 1.0), Trip.BIGGER);
	}

	private static String name(@Nullable Depth depth) {
		return depth == null ? REAL_WORLD : depth.name();
	}

	private static void remember(ServerPlayer player, String name) {
		CompoundTag saved = new CompoundTag();
		saved.putString("level", player.level().dimension().identifier().toString());
		saved.putDouble("x", player.getX());
		saved.putDouble("y", player.getY());
		saved.putDouble("z", player.getZ());
		if (name.equals(REAL_WORLD)) {
			describe(player, saved);
		}
		CompoundTag all = player.getPersistentData().getCompoundOrEmpty(WAY_BACK);
		all.put(name, saved);
		player.getPersistentData().put(WAY_BACK, all);
	}

	/** How bright it was where the player got too small, and what grew there. */
	private static void describe(ServerPlayer player, CompoundTag saved) {
		ServerLevel level = player.level();
		BlockPos eyes = BlockPos.containing(player.getEyePosition());
		int sky = level.getBrightness(LightLayer.SKY, eyes) - level.getSkyDarken();
		saved.putFloat("light", Math.max(DARKEST, Math.max(sky, level.getBrightness(LightLayer.BLOCK, eyes)) / 15.0F));
		level.getBiome(eyes).unwrapKey().ifPresent(biome -> saved.putString("biome", biome.identifier().toString()));
	}

	/**
	 * The pictures of the place above are only in the memory of the player's game, which is gone after logging in again.
	 * This is enough to keep the gap as dark and its grass as green as that place.
	 */
	private static void recallPlaceAbove(ServerPlayer player) {
		CompoundTag saved = realSpot(player);
		if (Depth.of(player.level()) == Depth.GAP && saved.contains("biome")) {
			Network.sendTo(player, new Network.PlaceAbove(Identifier.parse(saved.getStringOr("biome", "")), saved.getFloatOr("light", 0.0F)));
		}
	}

	/** Home the way the smallest world ends: normal size, falling out of the sky above this spot. */
	public static void fallHome(ServerPlayer player, ServerLevel level, Vec3 spot) {
		Homecoming.drop(player, level, spot);
	}

	/** Moves the player to another world without them seeing a loading screen. */
	public static void travel(ServerPlayer player, ServerLevel level, Vec3 spot, Trip trip) {
		Component hint = player.getVehicle() instanceof ToyCar ? Component.translatable("message.shrinkbeyond.too_far") : hint(Depth.of(level));
		player.stopRiding();
		Network.sendTo(player, new Network.Travel(trip));
		ARRIVING.put(player.getUUID(), new Arrival(hint, player.level().getServer().getTickCount() + LONGEST_LOADING));
		player.teleport(new TeleportTransition(level, spot, Vec3.ZERO, player.getYRot(), player.getXRot(), TeleportTransition.DO_NOTHING));
		// The game would only tell the player how big they are now a bit later.
		player.connection.send(new ClientboundUpdateAttributesPacket(player.getId(), player.getAttributes().getSyncableAttributes()));
	}

	/** The player's game finished drawing the new world. */
	public static void onArrived(ServerPlayer player) {
		Arrival arrival = ARRIVING.remove(player.getUUID());
		if (arrival != null && arrival.hint != null) {
			player.sendOverlayMessage(arrival.hint);
		}
	}

	@Nullable
	private static Component hint(@Nullable Depth depth) {
		return depth == null || depth == Depth.WHITE ? null
			: depth == Depth.INSIDE ? Component.translatable("message.shrinkbeyond.close_eyes", Component.keybind("key.sneak"), Component.keybind("key.shrinkbeyond.left_hip"))
			: Component.translatable("message.shrinkbeyond.hips", Component.keybind("key.shrinkbeyond.left_hip"), Component.keybind("key.shrinkbeyond.right_hip"));
	}

	private static void giveUpWaiting(MinecraftServer server) {
		for (UUID id : List.copyOf(ARRIVING.keySet())) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player != null && server.getTickCount() > ARRIVING.get(id).giveUpAt) {
				onArrived(player);
			}
		}
	}

	/** Nobody loses their things down here. Whoever gets beaten pops back up one size instead. */
	private static boolean onDeath(LivingDeathEvent event) {
		if (!(event.getEntity() instanceof ServerPlayer player) || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return false;
		}
		Depth depth = Depth.of(player.level());
		if (depth == null) {
			return false;
		}
		player.setHealth(6.0F);
		player.clearFire();
		player.level().playSound(null, player.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.5F, 1.5F);
		player.sendOverlayMessage(Component.translatable("message.shrinkbeyond.popped_up"));
		goBackTo(player, depth.bigger());
		return true;
	}

	/** The smaller you are, the less you weigh. */
	private static void applyWeight(Player player) {
		Depth depth = Depth.of(player.level());
		double gravity = depth == null ? 0.0 : switch (depth) {
			case MICROBES, NUMBERS, WHITE -> 0.0;
			case GAP, FOAM -> -0.5;
			case ATOMS, MARBLES, STRINGS -> -0.75;
			case INSIDE -> -1.0;
		};
		setModifier(player, Attributes.GRAVITY, gravity);
		setModifier(player, Attributes.FALL_DAMAGE_MULTIPLIER, depth == null ? 0.0 : -1.0);
		setModifier(player, Attributes.SUBMERGED_MINING_SPEED, depth == Depth.MICROBES ? 4.0 : 0.0);
	}

	private static void setModifier(Player player, Holder<Attribute> attribute, double amount) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (amount == 0.0) {
			instance.removeModifier(MODIFIER);
		} else {
			instance.addOrUpdateTransientModifier(new AttributeModifier(MODIFIER, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		}
	}
}
