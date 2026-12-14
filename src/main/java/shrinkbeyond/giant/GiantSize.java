package shrinkbeyond.giant;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerSleepInBedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.config.Limits;
import shrinkbeyond.config.Settings;
import shrinkbeyond.interact.Carrying;

/**
 * Being a giant is one attribute modifier, like being tiny. There are three sizes, 4, 16 and 64 times as big as normal.
 * The game cannot handle a body bigger than 16 times, so the biggest giants only look their size: what bumps into the
 * world is their middle, as big as the size before. The size after that does not fit into the world, see {@link Orbit}.
 */
public final class GiantSize {
	public static final double BIG = 4.0;
	public static final double HUGE = 16.0;
	public static final double COLOSSAL = 64.0;

	private static final Identifier MODIFIER = ShrinkBeyond.id("giant");
	private static final int CHANGE_TICKS = 16;
	/** Growing out over the clouds takes a little longer. */
	private static final int COLOSSAL_CHANGE_TICKS = 40;

	/** Where to look for room to grow, closest first. */
	private static final List<Vec3> OFFSETS = offsets();

	private static final Map<UUID, Change> CHANGING = new HashMap<>();

	/** @param buried whether they are coming up out of the ground */
	private record Change(double from, double to, int tick, boolean buried) {
		int ticks() {
			return Math.max(this.from, this.to) > HUGE * 1.01 ? COLOSSAL_CHANGE_TICKS : CHANGE_TICKS;
		}

		double scale() {
			// Slow at both ends when it is a long way.
			double done = (double) this.tick / this.ticks();
			double eased = this.ticks() == CHANGE_TICKS ? done : done * done * (3.0 - 2.0 * done);
			return this.from * Math.pow(this.to / this.from, eased);
		}

		Change next() {
			return new Change(this.from, this.to, this.tick + 1, this.buried);
		}

		/** The size they will have in a moment. */
		double soon() {
			return new Change(this.from, this.to, Math.min(this.ticks(), this.tick + 3), this.buried).scale();
		}
	}

	/** Lets a number in the game go higher than the game planned for. */
	public interface BiggestValue {
		void shrinkbeyond$setMaxValue(double value);
	}

	private GiantSize() {
	}

	public static void register() {
		((BiggestValue) Attributes.SCALE.value()).shrinkbeyond$setMaxValue(COLOSSAL);
		((BiggestValue) Attributes.STEP_HEIGHT.value()).shrinkbeyond$setMaxValue(32.0);
		((BiggestValue) Attributes.BLOCK_INTERACTION_RANGE.value()).shrinkbeyond$setMaxValue(256.0);
		((BiggestValue) Attributes.ENTITY_INTERACTION_RANGE.value()).shrinkbeyond$setMaxValue(256.0);
		// A giant saved before keeps what they could reach then, until it is worked out again.
		PlayerEvent.PlayerLoggedInEvent.BUS.addListener(event -> {
			if (isGiant(event.getEntity())) {
				setScale(event.getEntity(), scaleOf(event.getEntity()));
			}
		});
		TickEvent.ServerTickEvent.Post.BUS.addListener(event -> tick(event.server()));
		PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(event -> finishChanging(event.getEntity()));
		// A server that stops saves everybody first, and not all of them leave the usual way after that.
		ServerStoppingEvent.BUS.addListener(event -> event.getServer().getPlayerList().getPlayers().forEach(GiantSize::finishChanging));
		// Leaving the End makes a new player object without modifiers, which would reset the size.
		PlayerEvent.Clone.BUS.addListener(event -> {
			if (!event.isWasDeath() && isGiant(event.getOriginal())) {
				setScale(event.getEntity(), scaleOf(event.getOriginal()));
			}
		});
		// A drop that would break the legs of a normal player is a small step for a giant.
		LivingFallEvent.BUS.addListener(event -> {
			if (isGiant(event.getEntity())) {
				event.setDistance((float) (event.getDistance() / scaleOf(event.getEntity())));
			}
		});
		// Whoever is taller than the clouds does not even notice what something down on the ground does to their ankles.
		// A warden or a wither is something else.
		LivingAttackEvent.BUS.addListener(event -> {
			Entity attacker = event.getSource().getEntity();
			if (isColossal(event.getEntity()) && softness(event.getEntity(), event.getSource()) > HUGE * 1.01
				&& !isBoss(attacker)) {
				return true;
			}
			return false;
		});
		// A whole farm fits around a giant's ankles, and none of it can squeeze them.
		LivingAttackEvent.BUS.addListener(event -> {
			if (isGiant(event.getEntity()) && event.getSource().is(DamageTypes.CRAMMING)) {
				return true;
			}
			return false;
		});
		// An arrow that would hurt a normal player is a prick to someone this big.
		LivingHurtEvent.BUS.addListener(event -> {
			if (isGiant(event.getEntity())) {
				event.setAmount((float) (event.getAmount() / softness(event.getEntity(), event.getSource())));
			}
		});
		PlayerSleepInBedEvent.BUS.addListener(event -> {
			if (isGiant(event.getEntity())) {
				event.setResult(Player.BedSleepingProblem.OTHER_PROBLEM);
			}
		});
		EntityMountEvent.BUS.addListener(event -> {
			if (event.isMounting() && isGiant(event.getEntityMounting())) {
				return true;
			}
			return false;
		});
		GiantTravel.register();
	}

	public static boolean isGiant(Entity entity) {
		return entity instanceof Player player && player.getAttributes() != null && player.getAttribute(Attributes.SCALE).hasModifier(MODIFIER);
	}

	/** How much bigger than normal this player is right now, 1 for everything that is not a giant. */
	public static double scaleOf(Entity entity) {
		return isGiant(entity) ? ((Player) entity).getScale() : 1.0;
	}

	/**
	 * How many times less a hit does to this giant than it would to a normal player: as many times as the giant is bigger
	 * than whoever hit it, so giants still hurt each other. Dangers nobody caused, like lava, do what they always did.
	 */
	public static double softness(Entity giant, DamageSource source) {
		Entity attacker = source.getEntity() != null ? source.getEntity() : source.getDirectEntity();
		// What is in a bottle is already weaker on a giant, whoever threw it.
		if (attacker == null || source.getDirectEntity() instanceof AbstractThrownPotion || source.getDirectEntity() instanceof AreaEffectCloud) {
			return 1.0;
		}
		double theirs = attacker instanceof LivingEntity living ? size(living) : 1.0;
		// Nobody is too big for a warden or a wither. They hurt the biggest as much as the size before that.
		double scale = isBoss(attacker) ? Math.min(HUGE, scaleOf(giant)) : scaleOf(giant);
		return Math.max(1.0, scale / theirs);
	}

	/**
	 * How much of a shove that does not ask how heavy anyone is still moves this one. A giant stands as firm as against
	 * a blow, and the biggest do not even notice what they would not notice being hurt by. Everyone else gets all of it.
	 */
	public static double shoveLeft(Entity shoved, DamageSource from) {
		if (!isGiant(shoved)) {
			return 1.0;
		}
		if (isColossal(shoved) && softness(shoved, from) > HUGE * 1.01) {
			return 0.0;
		}
		return 1.0 - ((Player) shoved).getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
	}

	private static boolean isBoss(Entity attacker) {
		return attacker instanceof Warden || attacker instanceof WitherBoss;
	}

	/** How big a body is next to a normal player's: a warden or a golem is far more than their size setting says. */
	private static double size(LivingEntity body) {
		if (body instanceof Player) {
			return body.getScale();
		}
		EntityDimensions theirs = body.getDimensions(Pose.STANDING);
		EntityDimensions usual = EntityTypes.PLAYER.getDimensions();
		double size = Math.cbrt(theirs.width() * theirs.width() * theirs.height() / (usual.width() * usual.width() * usual.height()));
		// A zombie or a villager is a finger taller than a player, which is no difference.
		return Math.abs(size - 1.0) < 0.05 ? 1.0 : size;
	}

	/** One of the two biggest sizes. */
	public static boolean isHuge(Entity entity) {
		return scaleOf(entity) >= HUGE * 0.99;
	}

	/** Bigger than any body the game can handle, or on the way there. */
	public static boolean isColossal(Entity entity) {
		return scaleOf(entity) > HUGE * 1.01;
	}

	/** How tall someone is as they look, which for the biggest is far more than the part that bumps into the world. */
	public static double height(Entity entity) {
		return entity.getBbHeight() * scaleOf(entity) / bodyScale(entity);
	}

	/** How big the part of this giant is that bumps into the world. */
	public static double bodyScale(Entity entity) {
		return Math.min(scaleOf(entity), HUGE);
	}

	/** The body the game works with for one of the biggest giants, or null for everyone it can handle as they are. */
	@Nullable
	public static EntityDimensions body(LivingEntity entity, EntityDimensions dimensions) {
		if (!(entity instanceof Player) || entity.getAttributes() == null) {
			return null;
		}
		float scale = entity.getScale();
		if (scale <= HUGE * 1.0001) {
			return null;
		}
		float middle = (float) HUGE / scale;
		// The eyes stay where they belong, far above all that.
		return new EntityDimensions(dimensions.width() * middle, dimensions.height() * middle, dimensions.eyeHeight(), dimensions.attachments(), dimensions.fixed());
	}

	/** How deep a giant can stand in water before it counts as being in it. */
	public static double wadingDepth(Entity giant) {
		return height(giant) * 0.4;
	}

	public static boolean isWading(Entity entity) {
		return isGiant(entity)
			&& entity.getFluidHeight(FluidTags.WATER) < wadingDepth(entity)
			&& entity.getFluidHeight(FluidTags.LAVA) < wadingDepth(entity);
	}

	public static boolean isChanging(Player player) {
		return CHANGING.containsKey(player.getUUID());
	}

	/**
	 * Whether walls give way to this player: the biggest giants walk right through them, and anyone growing bursts out.
	 * The player's own game asks this too, and only knows the size.
	 */
	public static boolean breaksWalls(Entity entity) {
		double scale = scaleOf(entity);
		return scale > 1.0 && Math.abs(scale - BIG) > 0.01;
	}

	/** Whether this player breaks what they touch right now. Shrinking never breaks anything. */
	static boolean isBursting(ServerPlayer player) {
		Change change = CHANGING.get(player.getUUID());
		// To the very biggest, a house is a crumb between their toes. It stays whole.
		return change != null ? change.to > change.from && makesRoom(player) : isHuge(player) && !isColossal(player);
	}

	/** The size the player has, or is on the way to. */
	public static double target(ServerPlayer player) {
		Change change = CHANGING.get(player.getUUID());
		return change == null ? scaleOf(player) : change.to;
	}

	public static int ticksStillGrowing(ServerPlayer player) {
		Change change = CHANGING.get(player.getUUID());
		return change == null ? 0 : change.ticks() - change.tick;
	}

	/** Where the next size up would stand. Empty when there is none or no room for it. */
	public static Optional<Vec3> roomToGrow(Player player) {
		Optional<Vec3> room = Optional.empty();
		if (player.getVehicle() instanceof Player carrier) {
			// Off a friend's shoulder first: room is looked for where they will be standing, not up there.
			Vec3 seat = player.position();
			for (Vec3 spot : Carrying.besideCarrier(player, carrier)) {
				player.setPos(spot);
				room = roomHere(player);
				if (room.isPresent()) {
					break;
				}
			}
			player.setPos(seat);
		} else {
			room = roomHere(player);
		}
		if (room.isEmpty() && player instanceof ServerPlayer server && target(server) < COLOSSAL * 0.99) {
			tell(player, "no_room");
		}
		return room;
	}

	private static Optional<Vec3> roomHere(Player player) {
		double from = player instanceof ServerPlayer server ? target(server) : scaleOf(player);
		boolean biggest = from >= COLOSSAL * 0.99;
		double to = nextSize(from);
		// Whoever has dug themselves in stays there and comes up through the ground, and then the sky is open too.
		boolean buried = !biggest && Bursting.isBuried(player, to);
		if (biggest || buried) {
			return buried ? Optional.of(player.position()) : Optional.empty();
		}
		Optional<Vec3> room = to > HUGE && !hasOpenSky(player) ? Optional.empty()
			: findRoom(player, to, makesRoom(player));
		// Without any room they burst out right where they are, through whatever is there.
		return room.isEmpty() && Bursting.canForceOut(player, to) ? Optional.of(player.position()) : room;
	}

	/** Whether growing breaks what is in the way. */
	static boolean makesRoom(Player player) {
		return player.mayBuild() && Crushing.isAllowed(player.level()) && Settings.of(player.level()).burstOut();
	}

	/** Whether this spot is too tight for that size, so that it has to be broken open. */
	private static boolean isTight(Player player, double to) {
		AABB body = player.getDefaultDimensions(Pose.STANDING).scale((float) Math.min(to, HUGE)).makeBoundingBox(player.position()).deflate(0.01);
		return to > HUGE && !hasOpenSky(player) || !Crushing.hasRoom(player, body, makesRoom(player));
	}

	/** The size above this player's, which is {@link Settings#NO_LIMIT} for the one that does not fit into the world. */
	public static double sizeAfter(Player player) {
		double from = player instanceof ServerPlayer server ? target(server) : scaleOf(player);
		return Orbit.isIn(player.level()) || from >= COLOSSAL * 0.99 ? Settings.NO_LIMIT : nextSize(from);
	}

	private static double nextSize(double from) {
		return from >= HUGE * 0.99 ? COLOSSAL : from >= BIG * 0.99 ? HUGE : BIG;
	}

	/** The biggest size reaches up to the clouds, which takes a world with a sky and nothing overhead. */
	private static boolean hasOpenSky(Player player) {
		Level level = player.level();
		if (!SkyBodies.hasSky(level)) {
			return false;
		}
		boolean breaking = makesRoom(player);
		double body = player.getY() + 1.8 * HUGE;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(player.getBlockX(), 0, player.getBlockZ());
		for (int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) - 1; y > player.getY() + 2.0; y--) {
			BlockState state = level.getBlockState(pos.setY(y));
			// Water and leaves are no roof, and neither is anything low enough to burst through.
			if (!state.getCollisionShape(level, pos).isEmpty() && !state.is(BlockTags.LEAVES) && !(breaking && y < body && Crushing.givesWay(player, state, level, pos))) {
				return false;
			}
		}
		return true;
	}

	/** One size bigger, if there is one left. Returns false when there is no room for it. */
	public static boolean grow(ServerPlayer player) {
		if (!Limits.canGrow(player)) {
			tell(player, "biggest");
			return false;
		}
		if (target(player) >= COLOSSAL * 0.99) {
			// The next size does not fit into the world any more.
			Orbit.enter(player);
			return true;
		}
		Optional<Vec3> room = roomToGrow(player);
		if (room.isEmpty()) {
			return false;
		}
		double to = nextSize(target(player));
		player.stopRiding();
		if (player.isSleeping()) {
			player.stopSleeping();
		}
		Vec3 spot = room.get();
		if (!spot.equals(player.position())) {
			player.teleportTo(spot.x, spot.y, spot.z);
		}
		Change before = CHANGING.get(player.getUUID());
		boolean buried = before != null && before.buried || Bursting.isBuried(player, to) || isTight(player, to);
		start(player, scaleOf(player), to, buried);
		if (buried) {
			Bursting.begin(player, to);
		}
		return true;
	}

	/** Pressing a hip as a giant: right makes you bigger, left one size smaller again. */
	public static void press(ServerPlayer player, boolean smaller) {
		if (!smaller) {
			grow(player);
		} else if (target(player) > BIG) {
			shrink(player);
		}
	}

	/** One size smaller again. */
	public static void shrink(ServerPlayer player) {
		start(player, scaleOf(player), previousSize(target(player)), false);
	}

	static double previousSize(double from) {
		return from > HUGE * 1.01 ? HUGE : from > BIG * 1.01 ? BIG : 1.0;
	}

	private static void toNormal(ServerPlayer player) {
		start(player, scaleOf(player), 1.0, false);
	}

	/** The closest spot with room for the giant, which is allowed to be full of things they can break. */
	public static Optional<Vec3> findRoom(Player player, double scale, boolean breaking) {
		EntityDimensions size = player.getDefaultDimensions(Pose.STANDING).scale((float) Math.min(scale, HUGE));
		Vec3 eye = player.getEyePosition();
		double eyeHeight = eye.y - player.getY();
		for (Vec3 offset : OFFSETS) {
			Vec3 spot = player.position().add(offset);
			if (Crushing.hasRoom(player, size.makeBoundingBox(spot).deflate(0.01), breaking)
				&& (offset.lengthSqr() == 0.0 || Crushing.isWayClear(player, eye, spot.add(0.0, eyeHeight, 0.0), breaking))) {
				return Optional.of(spot);
			}
		}
		return Optional.empty();
	}

	private static List<Vec3> offsets() {
		int[] sideways = {0, 1, -1, 2, -2, 4, -4, 6, -6};
		int[] up = {0, 1, 2, 3, 4, 6, 8, 12, 16, 20, 24};
		List<Vec3> offsets = new ArrayList<>();
		for (int y : up) {
			for (int x : sideways) {
				for (int z : sideways) {
					offsets.add(new Vec3(x, y, z));
				}
			}
		}
		offsets.sort(Comparator.comparingDouble(Vec3::lengthSqr));
		return offsets;
	}

	/** Whoever leaves in the middle of it comes back at the size they were on their way to. */
	public static void finishChanging(Player leaving) {
		Change change = CHANGING.remove(leaving.getUUID());
		if (change == null) {
			return;
		}
		setScale(leaving, change.to);
		if (leaving instanceof ServerPlayer player) {
			if (change.buried) {
				Bursting.open(player, change.to, true);
			}
			if (change.to < change.from) {
				player.refreshDimensions();
				GiantTravel.stepClear(player);
			}
		}
	}

	/** Changes the size step by step. */
	private static void start(ServerPlayer player, double from, double to, boolean buried) {
		CHANGING.put(player.getUUID(), new Change(from, to, 0, buried));
		player.level().playSound(
			null, player.getX(), player.getY(), player.getZ(),
			to < from ? SoundEvents.PUFFER_FISH_BLOW_OUT : SoundEvents.PUFFER_FISH_BLOW_UP,
			SoundSource.PLAYERS, 2.0F, to < from ? 0.9F : 0.5F
		);
		player.level().sendParticles(ParticleTypes.POOF, player.getX(), player.getY() + from, player.getZ(), 30, 0.4 * from, 0.9 * from, 0.4 * from, 0.02);
	}

	/** One tick of getting bigger or smaller. */
	public static void advance(ServerPlayer player) {
		Change change = CHANGING.get(player.getUUID());
		if (change == null) {
			return;
		}
		change = change.next();
		if (change.tick < change.ticks()) {
			// The ground gives way just ahead of them.
			if (change.buried) {
				Bursting.open(player, change.soon(), false);
			}
			setScale(player, change.scale());
			CHANGING.put(player.getUUID(), change);
			return;
		}
		setScale(player, change.to);
		CHANGING.remove(player.getUUID());
		if (change.buried) {
			Bursting.open(player, change.to, true);
		}
		if (change.to < change.from) {
			player.refreshDimensions();
			GiantTravel.stepClear(player);
		}
		// Whatever the last bit of growing ran into goes too.
		if (change.to > change.from && makesRoom(player)) {
			player.refreshDimensions();
			Crushing.crushAround(player);
		}
	}

	private static void tick(MinecraftServer server) {
		for (UUID id : List.copyOf(CHANGING.keySet())) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player == null || !player.isAlive()) {
				CHANGING.remove(id);
			} else {
				advance(player);
			}
		}
	}

	/** How much faster than normal this player moves, 1 for everything that is not a giant. */
	public static double pace(Entity entity) {
		return paceAt(scaleOf(entity));
	}

	/** How much further than normal this player can hit, 1 for everything that is not a giant. */
	public static double arms(Entity entity) {
		return isGiant(entity) ? armsAt(scaleOf(entity)) : 1.0;
	}

	/** Whatever the size, they can reach down to the ground and to what stands on it, from up where their eyes are. */
	private static double armsAt(double scale) {
		return Math.max(Math.pow(scale, 0.75), Player.DEFAULT_EYE_HEIGHT * scale * 1.35 / Player.DEFAULT_ENTITY_INTERACTION_RANGE);
	}

	private static double paceAt(double scale) {
		// Past the size the game knows, the world could not keep up with any more speed than this.
		return scale <= HUGE ? Math.sqrt(scale) : Math.sqrt(HUGE) * Math.pow(scale / HUGE, 0.25);
	}

	/** Back to normal at once, whatever size they were on their way to. */
	public static void stopBeingOne(ServerPlayer player) {
		CHANGING.remove(player.getUUID());
		if (isGiant(player)) {
			setScale(player, 1.0);
		}
	}

	/**
	 * The game keeps everyone where their feet are and only looks a few blocks around. Most of a giant is further away
	 * than that, so those who reach into the area are added here.
	 *
	 * @param found who the game found, which is also what comes back
	 */
	public static List<Entity> addGiants(Level level, @Nullable Entity except, AABB area, Predicate<? super Entity> wanted, List<Entity> found) {
		for (Player player : level.players()) {
			if (player != except && isGiant(player) && wholeBody(player).intersects(area) && !found.contains(player) && wanted.test(player)) {
				found.add(player);
			}
		}
		return found;
	}

	/** Everything there is to see of them, which for the biggest is far more than the part that bumps into the world. */
	private static AABB wholeBody(Entity entity) {
		AABB middle = entity.getBoundingBox();
		if (!isColossal(entity)) {
			return middle;
		}
		double more = scaleOf(entity) / HUGE;
		double wider = (more - 1.0) / 2.0;
		return middle.inflate(middle.getXsize() * wider, 0.0, middle.getZsize() * wider).expandTowards(0.0, middle.getYsize() * (more - 1.0), 0.0);
	}

	/**
	 * Where someone can be hit. Giants hit each other all over. To everyone else the biggest are only their middle, or
	 * nobody could aim at anything near their feet, and the same goes for a giant who stands that close.
	 *
	 * @param from where the eyes of the one who hits are, or what they shot
	 */
	public static AABB bodyToHit(Entity target, @Nullable Entity by, Vec3 from) {
		Entity hitting = by instanceof Projectile shot && shot.getOwner() != null ? shot.getOwner() : by;
		AABB whole = isGiant(hitting) ? wholeBody(target) : target.getBoundingBox();
		return whole.contains(from) ? target.getBoundingBox() : whole;
	}

	/** Changes the size at once, without the animation. */
	public static void setScale(Player player, double scale) {
		double reach = Math.pow(scale, 0.75);
		double pace = paceAt(scale);
		boolean was = isGiant(player);
		set(player, Attributes.SCALE, scale);
		set(player, Attributes.MOVEMENT_SPEED, pace);
		set(player, ForgeMod.SWIM_SPEED.getHolder().get(), pace);
		set(player, Attributes.JUMP_STRENGTH, Math.cbrt(scale));
		set(player, Attributes.STEP_HEIGHT, reach);
		// Whatever the size, they can reach down to the ground and to what stands on it, from up where their eyes are.
		double eyes = Player.DEFAULT_EYE_HEIGHT * scale;
		set(player, Attributes.BLOCK_INTERACTION_RANGE, Math.max(reach, eyes * 1.4 / Player.DEFAULT_BLOCK_INTERACTION_RANGE));
		set(player, Attributes.ENTITY_INTERACTION_RANGE, armsAt(scale));
		set(player, Attributes.BLOCK_BREAK_SPEED, scale);
		set(player, Attributes.ATTACK_DAMAGE, Math.sqrt(scale));
		// These start at nothing, so they are added instead of multiplied. Explosions and wind charges have their own.
		modify(player, Attributes.KNOCKBACK_RESISTANCE, 1.0 - 1.0 / Math.sqrt(scale), AttributeModifier.Operation.ADD_VALUE);
		modify(player, Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, 1.0 - 1.0 / Math.sqrt(scale), AttributeModifier.Operation.ADD_VALUE);
		// Giants do not count towards sleeping, so the count changes the moment someone becomes one or stops.
		if (was != isGiant(player) && player.level() instanceof ServerLevel level) {
			level.updateSleepingPlayerList();
		}
	}

	private static void set(Player player, Holder<Attribute> attribute, double times) {
		modify(player, attribute, times - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	private static void modify(Player player, Holder<Attribute> attribute, double amount, AttributeModifier.Operation operation) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (instance == null) {
			return;
		}
		if (amount == 0.0) {
			instance.removeModifier(MODIFIER);
		} else {
			instance.addOrReplacePermanentModifier(new AttributeModifier(MODIFIER, amount, operation));
		}
	}

	private static void tell(Player player, String message) {
		player.sendOverlayMessage(Component.translatable("message.shrinkbeyond." + message));
	}
}
