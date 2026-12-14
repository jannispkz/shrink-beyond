package shrinkbeyond.client;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.depth.Creature;
import shrinkbeyond.mixin.client.ClientAvatarStateAccessor;
import shrinkbeyond.mixin.client.EntityAccessor;
import shrinkbeyond.mixin.client.ItemEntityAccessor;
import shrinkbeyond.mixin.client.WalkAnimationAccessor;
import shrinkbeyond.size.Soaked;

/**
 * What lives in the place above the gap. To someone as small as a speck these are giants, so they move slowly. They are
 * not part of the world the player is in, and are only ever drawn into the pictures of the old place.
 */
public final class Giants {
	/** How far one of them walks in a tick. Less than they really do, so that they feel heavy. */
	private static final double STRIDE = 0.035;
	/** Those who fall behind hurry up, by this much of what is left. */
	private static final double HURRY = 0.02;
	/** Further than this in one go is not walking. */
	private static final double JUMP = 8.0;
	private static final float TURN = 3.0F;
	/** As much light from the sky as there is. How dark that looks is up to the world the player is in. */
	private static final int LIGHT = LightCoordsUtil.pack(0, 15);

	private static final Map<UUID, Giant> GIANTS = new LinkedHashMap<>();
	private static boolean photographing;

	private static int lastNumber;

	private Giants() {
	}

	/** Whether the photo that has to stay empty is being taken right now. */
	public static boolean isPhotographing() {
		return photographing;
	}

	static void setPhotographing(boolean photographing) {
		Giants.photographing = photographing;
	}

	static void clear() {
		GIANTS.clear();
	}

	/** Called with what the player still sees right in front of them. */
	static void remember(List<Entity> creatures) {
		clear();
		follow(creatures.stream().map(Creature::of).toList());
		creatures.forEach(creature -> GIANTS.get(creature.getUUID()).original = creature);
	}

	/** Called with everything that is there now. */
	public static void follow(List<Creature> creatures) {
		GIANTS.keySet().retainAll(creatures.stream().map(Creature::id).collect(Collectors.toSet()));
		for (Creature creature : creatures) {
			GIANTS.computeIfAbsent(creature.id(), id -> new Giant(creature)).follow(creature);
		}
	}

	static void tick(ClientLevel level) {
		for (Giant giant : GIANTS.values()) {
			if (giant.latest.vehicle() == null || !GIANTS.containsKey(giant.latest.vehicle())) {
				giant.walk(level);
			}
		}
		// Riders go where their ride goes, so that has to have moved first.
		for (Giant giant : GIANTS.values()) {
			Giant ride = giant.latest.vehicle() == null ? null : GIANTS.get(giant.latest.vehicle());
			if (ride != null) {
				giant.sit(level, ride);
			}
		}
	}

	static boolean isAnyIn(ClientLevel level, Frustum frustum) {
		return GIANTS.values().stream().anyMatch(giant -> giant.isIn(level, frustum));
	}

	/**
	 * @param camera where the player looked at the place from
	 */
	static void draw(ClientLevel level, Frustum frustum, CameraRenderState camera, float partialTick, SubmitNodeCollector drawing) {
		EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
		for (Giant giant : GIANTS.values()) {
			if (giant.isIn(level, frustum)) {
				Entity body = giant.body;
				Vec3 spot = body.getPosition(partialTick).subtract(camera.pos);
				EntityRenderState state = dispatcher.extractEntity(body, partialTick);
				state.lightCoords = LIGHT;
				state.shadowPieces.clear();
				dispatcher.submit(state, camera, spot.x, spot.y, spot.z, new PoseStack(), drawing);
			}
		}
	}

	private static final class Giant {
		/** What it was like when it was first seen, which is where it starts. */
		private final Creature first;
		private Creature latest;
		/** Where it really went, which it has not walked yet. */
		private final Deque<Vec3> path = new ArrayDeque<>();
		@Nullable
		private Entity body;
		/** The real one, until there is a body that can take over how it was moving. */
		@Nullable
		private Entity original;

		private Giant(Creature creature) {
			this.first = creature;
			this.latest = creature;
		}

		private void follow(Creature creature) {
			Vec3 last = !this.path.isEmpty() ? this.path.peekLast() : this.body != null ? this.body.position() : this.first.position();
			if (last.distanceTo(creature.position()) > JUMP) {
				this.path.clear();
				if (this.body != null) {
					this.body.setPos(creature.position());
					this.body.setOldPosAndRot();
				} else {
					this.path.add(creature.position());
				}
			} else if (last.distanceTo(creature.position()) > 0.02) {
				this.path.add(creature.position());
			}
			Creature before = this.latest;
			this.latest = creature;
			if (this.body != null) {
				// Hearing the same thing again would start some movements all over.
				this.dress(this.body, creature.data().stream().filter(value -> !before.data().contains(value)).toList());
			}
		}

		/** Every world needs a body of its own. Null when this kind of thing cannot be made. */
		@Nullable
		private Entity body(ClientLevel level) {
			if (this.body != null && this.body.level() == level) {
				return this.body;
			}
			Creature creature = this.latest;
			Entity made = creature.type() == EntityTypes.PLAYER
				? new RemotePlayer(level, new GameProfile(creature.id(), creature.playerName()))
				: creature.type().create(level, EntitySpawnReason.LOAD);
			if (made != null) {
				made.setUUID(creature.id());
				// The game numbers what the server knows about, from one up. Nothing can be drawn without a number.
				made.setId(--lastNumber);
				// Carries on where the body in the last world was.
				Entity old = this.body;
				made.setPos(old != null ? old.position() : this.first.position());
				made.setYRot(old != null ? old.getYRot() : this.first.bodyYaw());
				made.setXRot(old != null ? old.getXRot() : this.first.pitch());
				made.setOldPosAndRot();
				if (made instanceof LivingEntity living) {
					living.yBodyRot = living.yBodyRotO = old instanceof LivingEntity before ? before.yBodyRot : this.first.bodyYaw();
					living.yHeadRot = living.yHeadRotO = old instanceof LivingEntity before ? before.yHeadRot : this.first.headYaw();
				}
				this.dress(made, creature.data());
				stayStill(made);
				if (this.original != null) {
					copyMovement(this.original, made);
					this.original = null;
				}
			}
			this.body = made;
			return made;
		}

		/** Legs and spinning items have to be exactly as in the photo, or they would be seen twice while it fades. */
		private static void copyMovement(Entity from, Entity to) {
			to.tickCount = from.tickCount;
			if (from instanceof LivingEntity real && to instanceof LivingEntity copy) {
				WalkAnimationAccessor legs = (WalkAnimationAccessor) copy.walkAnimation;
				legs.shrinkbeyond$setOldSpeed(real.walkAnimation.speed(0.0F));
				legs.shrinkbeyond$setPosition(((WalkAnimationAccessor) real.walkAnimation).shrinkbeyond$position());
				legs.shrinkbeyond$setPositionScale(((WalkAnimationAccessor) real.walkAnimation).shrinkbeyond$positionScale());
				copy.walkAnimation.setSpeed(real.walkAnimation.speed());
			}
			if (from instanceof ItemEntity real && to instanceof ItemEntity copy) {
				((ItemEntityAccessor) copy).shrinkbeyond$setAge(real.getAge());
				((ItemEntityAccessor) copy).shrinkbeyond$setBobOffset(real.bobOffs);
			}
		}

		private void dress(Entity body, List<SynchedEntityData.DataValue<?>> news) {
			if (!news.isEmpty()) {
				body.getEntityData().assignValues(news);
			}
			((Soaked) body).shrinkbeyond$setSoaked(this.latest.inWater());
			if (body instanceof LivingEntity living) {
				AttributeInstance scale = living.getAttribute(Attributes.SCALE);
				if (scale != null && scale.getBaseValue() != this.latest.scale()) {
					scale.setBaseValue(this.latest.scale());
					living.refreshDimensions();
				}
				for (EquipmentSlot slot : EquipmentSlot.values()) {
					ItemStack worn = this.latest.equipment().get(slot.ordinal());
					if (!ItemStack.matches(living.getItemBySlot(slot), worn)) {
						living.setItemSlot(slot, worn.copy());
					}
				}
			}
		}

		private void walk(ClientLevel level) {
			Entity body = this.body(level);
			if (body == null) {
				return;
			}
			((EntityAccessor) body).shrinkbeyond$setVehicle(null);
			body.setOldPosAndRot();
			Vec3 from = body.position();
			Vec3 to = this.next(from);
			body.setPos(to);
			Vec3 step = to.subtract(from);
			boolean walking = step.horizontalDistance() > 0.005;
			// Walks forwards, and only turns where the real one looks once it is there.
			this.turn(body, walking ? (float) (Mth.atan2(step.z, step.x) * Mth.RAD_TO_DEG) - 90.0F : this.latest.bodyYaw(), walking);
			if (body instanceof LivingEntity living) {
				living.walkAnimation.update((float) Math.min(step.horizontalDistance() * 4.0, 1.0), 0.4F, living.isBaby() ? 3.0F : 1.0F);
			}
		}

		private void sit(ClientLevel level, Giant ride) {
			Entity body = this.body(level);
			if (body == null || ride.body == null) {
				return;
			}
			((EntityAccessor) body).shrinkbeyond$setVehicle(ride.body);
			body.setOldPosAndRot();
			this.path.clear();
			body.setPos(ride.body.position().add(this.latest.position().subtract(ride.latest.position())));
			this.turn(body, this.latest.bodyYaw(), false);
		}

		private Vec3 next(Vec3 spot) {
			double left = 0.0;
			Vec3 last = spot;
			for (Vec3 point : this.path) {
				left += last.distanceTo(point);
				last = point;
			}
			double stride = Math.max(STRIDE, left * HURRY);
			while (!this.path.isEmpty() && stride > 0.0) {
				Vec3 goal = this.path.peekFirst();
				double distance = spot.distanceTo(goal);
				if (distance > stride) {
					return spot.lerp(goal, stride / distance);
				}
				spot = goal;
				stride -= distance;
				this.path.removeFirst();
			}
			return spot;
		}

		private void turn(Entity body, float yaw, boolean walking) {
			body.tickCount++;
			body.setXRot(Mth.approachDegrees(body.getXRot(), this.latest.pitch(), TURN));
			if (body instanceof ItemEntity item) {
				((ItemEntityAccessor) item).shrinkbeyond$setAge(item.getAge() + 1);
			}
			if (!(body instanceof LivingEntity living)) {
				body.setYRot(Mth.approachDegrees(body.getYRot(), yaw, TURN));
				return;
			}
			living.yBodyRotO = living.yBodyRot;
			living.yHeadRotO = living.yHeadRot;
			living.yBodyRot = Mth.approachDegrees(living.yBodyRot, yaw, TURN);
			float head = living.yBodyRot + (walking ? 0.0F : Mth.wrapDegrees(this.latest.headYaw() - this.latest.bodyYaw()));
			living.yHeadRot = Mth.approachDegrees(living.yHeadRot, head, TURN);
			living.setYRot(living.yBodyRot);
			stayStill(living);
		}

		/** Capes swing with how fast their owner moves, which is worked out from here. */
		private static void stayStill(Entity body) {
			if (body instanceof AbstractClientPlayer player) {
				ClientAvatarStateAccessor cape = (ClientAvatarStateAccessor) player.avatarState();
				cape.shrinkbeyond$setX(player.getX());
				cape.shrinkbeyond$setOldX(player.getX());
				cape.shrinkbeyond$setY(player.getY());
				cape.shrinkbeyond$setOldY(player.getY());
				cape.shrinkbeyond$setZ(player.getZ());
				cape.shrinkbeyond$setOldZ(player.getZ());
			}
		}

		private boolean isIn(ClientLevel level, Frustum frustum) {
			Entity body = this.body(level);
			return body != null && frustum.isVisible(body.getBoundingBox().inflate(1.0));
		}
	}
}
