package shrinkbeyond.size;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.giant.GiantSize;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.interact.Carrying;
import shrinkbeyond.little.LittleTnt;
import shrinkbeyond.play.TinyItem;

/**
 * Being tiny is one attribute modifier that shrinks a player to 1/16, so one texture pixel feels like one block.
 * A speck is another 16 times smaller. Attributes save, sync and reset on death by themselves.
 */
public final class TinySize {
	public static final double TINY_SCALE = 1.0 / 16.0;
	public static final double SPECK_SCALE = TINY_SCALE * TINY_SCALE;
	/** How far away the biggest tiny things are still drawn, in blocks. */
	private static final double SIGHT = 40.0;
	/** How much of the usual distance a tiny player is noticed from. */
	public static final double NOTICED = 0.1;

	static final ResourceLocation MODIFIER = ShrinkBeyond.id("tiny");
	private static final int CHANGE_TICKS = 10;
	private static final float BOTTLE_DAMAGE = 4.0F;

	/** Everything that has to shrink together for jumping, falling and reaching to feel normal. */
	private static final List<Holder<Attribute>> SCALED = List.of(
		Attributes.SCALE,
		Attributes.GRAVITY,
		Attributes.JUMP_STRENGTH,
		Attributes.STEP_HEIGHT,
		Attributes.BLOCK_INTERACTION_RANGE,
		Attributes.ENTITY_INTERACTION_RANGE
	);

	private static final Map<UUID, Change> CHANGING = new HashMap<>();

	/** @param tight whether there is no room for it, and what is in the way breaks */
	private record Change(double from, double to, int tick, boolean tight) {
		double scale() {
			return this.from * Math.pow(this.to / this.from, (double) this.tick / CHANGE_TICKS);
		}

		Change next() {
			return new Change(this.from, this.to, this.tick + 1, this.tight);
		}
	}

	private TinySize() {
	}

	public static void register() {
		((SmallestValue) Attributes.SCALE.value()).shrinkbeyond$setMinValue(SPECK_SCALE);
		TinyAnimals.register();
		MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent.Post event) -> tickChanges(event.getServer()));
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> finishChanging(event.getEntity()));
		// A server that stops saves everybody first, and not all of them leave the usual way after that.
		MinecraftForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> event.getServer().getPlayerList().getPlayers().forEach(TinySize::finishChanging));
		// Leaving the End makes a new player object without modifiers, which would reset the size.
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.Clone event) -> {
			if (!event.isWasDeath() && isTiny(event.getOriginal())) {
				setScale(event.getEntity(), scaleOf(event.getOriginal()));
			}
		});
		MinecraftForge.EVENT_BUS.addListener((ProjectileImpactEvent event) -> {
			if (event.getProjectile() instanceof ThrownPotion bottle && !bottle.level().isClientSide) {
				breakOnTheTiny(bottle, event.getRayTraceResult());
			}
		});
		// The air slows someone this small long before they are fast enough to get hurt.
		MinecraftForge.EVENT_BUS.addListener((LivingFallEvent event) -> {
			if (isTiny(event.getEntity()) || TinyAnimals.is(event.getEntity())) {
				event.setCanceled(true);
			}
		});
		// A hit throws a tiny player as far for their size as anyone else, not across the room.
		MinecraftForge.EVENT_BUS.addListener((LivingKnockBackEvent event) -> {
			LivingEntity struck = event.getEntity();
			double strength = event.getStrength() * scaleOf(struck);
			// The game does not say who knocks, but it noted who has just hit.
			if (struck.getLastHurtByMobTimestamp() == struck.tickCount) {
				strength *= force(struck.getLastHurtByMob(), struck);
			}
			event.setStrength((float) strength);
		});
		// Someone tiny barely hurts what is far bigger than them.
		MinecraftForge.EVENT_BUS.addListener((LivingHurtEvent event) ->
			event.setAmount((float) (event.getAmount() * force(event.getSource().getDirectEntity(), event.getEntity()))));
		// Arrows and thrown things start just under the eyes, and that much lower than a tiny player's eyes is the floor.
		MinecraftForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
			if (!event.loadedFromDisk() && event.getEntity() instanceof Projectile thrown && thrown.getOwner() instanceof Player player && isTiny(player)
				&& Math.abs(thrown.getY() - (player.getEyeY() - 0.1F)) < 1.0E-4) {
				thrown.setPos(thrown.getX(), player.getEyeY() - 0.1F * scaleOf(player), thrown.getZ());
			}
		});
		// Tiny players were saved with no fall damage at all before.
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> setModifier(event.getEntity(), Attributes.FALL_DAMAGE_MULTIPLIER, 0.0));
		// Monsters only notice a tiny player from up close. Running away from them is impossible at that size.
		MinecraftForge.EVENT_BUS.addListener((LivingEvent.LivingVisibilityEvent event) -> {
			if (isTiny(event.getEntity())) {
				event.modifyVisibility(NOTICED);
			}
		});
	}

	/**
	 * How much of a blow with the hand gets across: as much as the one striking is big next to what they strike, and all
	 * of it when that is no bigger than they are. Giants see to that themselves, see {@link GiantSize#softness}.
	 */
	public static double force(@Nullable Entity attacker, LivingEntity struck) {
		if (attacker == null || !isTiny(attacker) && !TinyAnimals.is(attacker) || GiantSize.isGiant(struck)) {
			return 1.0;
		}
		return Math.min(1.0, EntityType.PLAYER.getHeight() * scaleOf(attacker) / struck.getDimensions(Pose.STANDING).height());
	}

	/** A bottle is a lot of glass to have come down on someone tiny. Their own throws are left alone. */
	private static void breakOnTheTiny(ThrownPotion bottle, HitResult hit) {
		Entity struck = hit instanceof EntityHitResult found ? found.getEntity() : null;
		AABB glass = AABB.ofSize(hit.getLocation(), bottle.getBbWidth(), bottle.getBbHeight(), bottle.getBbWidth());
		for (Player player : bottle.level().players()) {
			if (isTiny(player) && player != bottle.getOwner() && (player == struck || player.getBoundingBox().intersects(glass))) {
				int safeFor = player.invulnerableTime;
				if (player.hurt(bottle.damageSources().thrown(bottle, bottle.getOwner()), BOTTLE_DAMAGE)) {
					// Otherwise what is in the bottle could not hurt them as well.
					player.invulnerableTime = safeFor;
				}
			}
		}
	}

	public static boolean isTiny(Entity entity) {
		return entity instanceof Player player && player.getAttributes() != null && player.getAttribute(Attributes.SCALE).hasModifier(MODIFIER);
	}

	/**
	 * Whether tiny gear, food and the like are this one's size. Further down players are only drawn big, and count as
	 * tiny for all of that.
	 */
	public static boolean usesTinyThings(Entity entity) {
		return isTiny(entity) || entity instanceof Player player && Depth.of(player.level()) != null;
	}

	/** A tiny player, animal, item or bit of experience, which fit into the same places. */
	public static boolean fitsInTinyPlaces(Entity entity) {
		return isTiny(entity) || TinyAnimals.is(entity) || entity instanceof ItemEntity item && TinyItem.isTiny(item.getItem())
			|| TinyOrbs.is(entity) || entity instanceof LittleTnt;
	}

	/** Whether something tiny is drawn from this far off, squared: as far as the normal one would be, but no further than a tiny friend. */
	public static boolean isInSight(Entity tiny, double distance) {
		double far = tiny.getBoundingBox().getSize() / TINY_SCALE * 64.0 * Entity.getViewScale();
		return distance < SIGHT * SIGHT && distance < far * far;
	}

	/** Even smaller than tiny, or getting there right now. */
	public static boolean isSpeck(Entity entity) {
		return scaleOf(entity) < TINY_SCALE;
	}

	/** How much smaller than normal a tiny player or animal is right now, 1 for everything else. */
	public static double scaleOf(Entity entity) {
		return isTiny(entity) || TinyAnimals.is(entity) ? ((LivingEntity) entity).getScale() : 1.0;
	}

	public static void shrink(ServerPlayer player) {
		// A speck is too small to sit on anything.
		if (isTiny(player)) {
			player.stopRiding();
		}
		start(player, scaleOf(player), isTiny(player) ? SPECK_SCALE : TINY_SCALE, false);
	}

	public static boolean isChanging(Player player) {
		return CHANGING.containsKey(player.getUUID());
	}

	/** The size above this tiny player's. */
	public static double sizeAfter(Player player) {
		return isSpeck(player) ? TINY_SCALE : 1.0;
	}

	/** How big a player is going to be once they are done changing, as {@link #scaleOf} says it. */
	public static double scaleAfterChanging(Player player) {
		Change change = CHANGING.get(player.getUUID());
		return change == null ? scaleOf(player) : change.to;
	}

	/**
	 * Grows the player back, moving them to the nearest spot they fit. Without one they burst out of wherever they are.
	 * Does nothing and returns false when what is in the way is not theirs to break, or nobody's.
	 */
	public static boolean grow(ServerPlayer player) {
		double scale = sizeAfter(player);
		Optional<Vec3> room = findRoomToGrow(player, scale);
		boolean tight = room.isEmpty();
		if (tight) {
			room = findWayOut(player, scale, null);
		}
		if (room.isEmpty()) {
			return false;
		}

		Vec3 spot = room.get();
		// Whatever they sit on would pull them back to its seat, wherever there is room to grow or not.
		player.stopRiding();
		player.teleportTo(spot.x, spot.y, spot.z);
		start(player, scaleOf(player), scale, tight);
		return true;
	}

	/**
	 * Whether {@link #grow} would do something, be it that there is room or that they can burst out.
	 *
	 * @param gone a block that will be out of the way by then
	 */
	public static boolean canGrow(ServerPlayer player, @Nullable BlockPos gone) {
		double scale = sizeAfter(player);
		return findRoomToGrow(player, scale, gone).isPresent() || findWayOut(player, scale, gone).isPresent();
	}

	private static Optional<Vec3> findWayOut(ServerPlayer player, double scale, @Nullable BlockPos gone) {
		if (Carrying.carrierOf(player) instanceof Player carrier) {
			return Carrying.besideCarrier(player, carrier).stream().flatMap(feet -> Breakout.find(player, feet, scale, gone).stream()).findFirst();
		}
		return Breakout.find(player, player.position(), scale, gone);
	}

	public static Optional<Vec3> findRoomToGrow(Player player, double scale) {
		return findRoomToGrow(player, scale, null);
	}

	/** The room there would be with the block at {@code gone} out of the way. */
	public static Optional<Vec3> findRoomToGrow(Player player, double scale, @Nullable BlockPos gone) {
		// Off a friend's shoulder first: room is looked for where they will be standing, not up there.
		if (Carrying.carrierOf(player) instanceof Player carrier) {
			return Carrying.besideCarrier(player, carrier).stream().flatMap(feet -> findRoomToGrow(player, feet, scale, gone).stream()).findFirst();
		}
		return findRoomToGrow(player, player.position(), scale, gone);
	}

	private static Optional<Vec3> findRoomToGrow(Player player, Vec3 feet, double scale, @Nullable BlockPos gone) {
		EntityDimensions size = player.getDefaultDimensions(Pose.STANDING).scale((float) scale);
		Vec3 eye = feet.add(0.0, player.getEyeHeight(), 0.0);
		Vec3 best = null;
		double bestDistance = Double.MAX_VALUE;

		for (int up = 0; up <= 16; up++) {
			for (int x = -5; x <= 5; x++) {
				for (int z = -5; z <= 5; z++) {
					Vec3 offset = new Vec3(x / 10.0, up / 16.0, z / 10.0).scale(scale);
					double distance = offset.lengthSqr();
					Vec3 spot = feet.add(offset);
					// Full size again, the holes only tiny players fit through are no room to grow in.
					if (distance < bestDistance
						&& isFree(player.level(), scale == 1.0 ? null : player, size.makeBoundingBox(spot).deflate(1.0E-5 * scale), gone)
						&& canSee(player, eye, spot, gone)) {
						best = spot;
						bestDistance = distance;
					}
				}
			}
		}

		return Optional.ofNullable(best);
	}

	private static boolean isFree(Level level, @Nullable Entity entity, AABB body, @Nullable BlockPos gone) {
		if (gone == null) {
			return level.noCollision(entity, body);
		}
		AABB block = new AABB(gone).inflate(1.0E-6);
		for (VoxelShape shape : level.getBlockCollisions(entity, body)) {
			AABB solid = shape.bounds();
			if (!(block.contains(solid.minX, solid.minY, solid.minZ) && block.contains(solid.maxX, solid.maxY, solid.maxZ))) {
				return false;
			}
		}
		return level.getEntityCollisions(entity, body).isEmpty();
	}

	/** Keeps growing from pushing someone through a thin wall or floor. */
	static boolean canSee(Player player, Vec3 eye, Vec3 spot, @Nullable BlockPos gone) {
		Vec3 above = new Vec3(eye.x, spot.y + player.getEyeHeight(), eye.z);
		Vec3 target = spot.add(0.0, player.getEyeHeight(), 0.0);
		return isClear(player, eye, above, gone) && isClear(player, above, target, gone);
	}

	private static boolean isClear(Player player, Vec3 from, Vec3 to, @Nullable BlockPos gone) {
		ClipContext line = new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player) {
			@Override
			public VoxelShape getBlockShape(BlockState state, BlockGetter level, BlockPos pos) {
				return pos.equals(gone) ? Shapes.empty() : super.getBlockShape(state, level, pos);
			}
		};
		return player.level().clip(line).getType() == HitResult.Type.MISS;
	}

	/** Changes the size step by step. */
	private static void start(ServerPlayer player, double from, double to, boolean tight) {
		CHANGING.put(player.getUUID(), new Change(from, to, 0, tight));
		player.level().playSound(
			null, player.getX(), player.getY(), player.getZ(),
			to < from ? SoundEvents.PUFFER_FISH_BLOW_OUT : SoundEvents.PUFFER_FISH_BLOW_UP,
			SoundSource.PLAYERS, 1.0F, to < from ? 1.6F : 0.8F
		);
		player.serverLevel().sendParticles(ParticleTypes.POOF, player.getX(), player.getY() + 0.1 * from, player.getZ(), 12, 0.4 * from, 0.05 * from, 0.4 * from, 0.02);
	}

	/** Whoever leaves in the middle of it comes back at the size they were on their way to. */
	public static void finishChanging(Player player) {
		Change change = CHANGING.remove(player.getUUID());
		if (change != null) {
			if (change.tight && player instanceof ServerPlayer server) {
				Breakout.open(server, change.to, change.to);
			}
			setScale(player, change.to);
			if (change.to == 1.0 && player instanceof ServerPlayer server) {
				TinyItem.takeOffArmour(server);
			}
		}
	}

	private static void tickChanges(MinecraftServer server) {
		Iterator<Map.Entry<UUID, Change>> changes = CHANGING.entrySet().iterator();
		while (changes.hasNext()) {
			Map.Entry<UUID, Change> entry = changes.next();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null || !player.isAlive()) {
				changes.remove();
				continue;
			}

			Change change = entry.getValue().next();
			// Someone who grows in mid air was slow until now, so only the rest of the way down counts.
			if (change.to > change.from) {
				player.resetFallDistance();
			}
			if (change.tight) {
				Breakout.open(player, change.tick >= CHANGE_TICKS ? change.to : change.scale(), change.to);
			}
			if (change.tick >= CHANGE_TICKS) {
				setScale(player, change.to);
				changes.remove();
				if (change.to == 1.0) {
					TinyItem.takeOffArmour(player);
				}
			} else {
				setScale(player, change.scale());
				entry.setValue(change);
			}
		}
	}

	/** Added to the size attribute by a mixin, because the game does not allow anything smaller than tiny. */
	public interface SmallestValue {
		void shrinkbeyond$setMinValue(double value);
	}

	/** Added by a mixin to the ways of looking for someone, for the ones that look for food in their hand. */
	public interface FoodLook {
		void shrinkbeyond$lookForFood();
	}

	/** Changes the size at once, without the animation. */
	public static void setScale(LivingEntity body, double scale) {
		for (Holder<Attribute> attribute : SCALED) {
			setModifier(body, attribute, scale - 1.0);
		}
		setModifier(body, ForgeMod.SWIM_SPEED.getHolder().get(), scale - 1.0);
	}

	private static void setModifier(LivingEntity body, Holder<Attribute> attribute, double amount) {
		AttributeInstance instance = body.getAttribute(attribute);
		if (instance == null) {
			return;
		}
		if (amount == 0.0) {
			instance.removeModifier(MODIFIER);
		} else {
			instance.addOrReplacePermanentModifier(new AttributeModifier(MODIFIER, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		}
	}
}
