package shrinkbeyond.interact;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinySize;

/**
 * A foot coming down where a tiny player is knocks them out of the way. It does no harm, and standing still next to
 * someone, or walking into their foot, does no more than the game's own gentle pushing. Giants see to their own feet.
 */
public final class Stepping {
	/** Enough to end up beside whoever it was, about half a block away. */
	private static final double ASIDE = 0.08;
	private static final double HOP = 0.03;
	/** How far in a tick counts as taking a step, as coming down, and as not having walked there at all. */
	private static final double STEP = 0.02;
	private static final double DROP = 0.1;
	private static final double TELEPORT = 8.0;

	/** Where the big ones around each tiny player were a tick ago. The game does not say how a player moves. */
	private static final Map<UUID, Map<UUID, Vec3>> AROUND = new HashMap<>();

	private Stepping() {
	}

	static void register() {
		MinecraftForge.EVENT_BUS.addListener((TickEvent.PlayerTickEvent.Post event) -> {
			if (event.player instanceof ServerPlayer player) {
				tick(player);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> AROUND.remove(event.getEntity().getUUID()));
	}

	private static void tick(ServerPlayer small) {
		if (!TinySize.isTiny(small) || !small.isAlive() || small.isSpectator() || small.isPassenger() || small.isSleeping()
			|| small.getAbilities().flying) {
			AROUND.remove(small.getUUID());
			return;
		}
		Map<UUID, Vec3> before = AROUND.getOrDefault(small.getUUID(), Map.of());
		Map<UUID, Vec3> now = new HashMap<>();
		// From well above, to know where someone was before they landed.
		for (LivingEntity big : small.level().getEntitiesOfClass(LivingEntity.class, small.getBoundingBox().inflate(2.0, 4.0, 2.0), other -> isBig(other, small))) {
			now.put(big.getUUID(), big.position());
			Vec3 was = before.get(big.getUUID());
			if (was != null && isUnderFoot(small, big)) {
				shove(small, big, big.position().subtract(was));
			}
		}
		AROUND.put(small.getUUID(), now);
	}

	/** A player or a mob of normal size. Someone who is after them is not stepping on them by accident. */
	private static boolean isBig(LivingEntity other, ServerPlayer small) {
		return (other instanceof Player || other instanceof Mob) && other.isAlive() && !other.isSpectator()
			&& !TinySize.isTiny(other) && !TinyAnimals.is(other) && !GiantSize.isGiant(other)
			&& !(other instanceof Mob mob && mob.getTarget() == small);
	}

	/** Whether their feet are where the tiny one is, not just some other part of them. */
	private static boolean isUnderFoot(ServerPlayer small, LivingEntity big) {
		AABB body = small.getBoundingBox();
		AABB over = big.getBoundingBox();
		return over.maxX > body.minX && over.minX < body.maxX && over.maxZ > body.minZ && over.minZ < body.maxZ
			&& big.getY() < body.maxY && big.getY() > body.minY - 0.2;
	}

	private static void shove(ServerPlayer small, LivingEntity big, Vec3 moved) {
		Vec3 walked = new Vec3(moved.x, 0.0, moved.z);
		boolean steps = big.onGround() && walked.length() > STEP;
		boolean lands = moved.y < -DROP;
		if (!steps && !lands || moved.length() > TELEPORT) {
			return;
		}
		Vec3 away = new Vec3(small.getX() - big.getX(), 0.0, small.getZ() - big.getZ());
		if (walked.length() > STEP) {
			// Out of the way to the side. Straight ahead they would only be stepped on again.
			Vec3 forward = walked.normalize();
			away = away.subtract(forward.scale(away.dot(forward)));
			if (away.lengthSqr() < 1.0E-6) {
				away = new Vec3(-forward.z, 0.0, forward.x);
			}
		} else if (away.lengthSqr() < 1.0E-6) {
			away = Vec3.directionFromRotation(0.0F, big.getYRot());
		}
		away = away.normalize().scale(ASIDE);
		small.setDeltaMovement(away.x, Math.max(small.getDeltaMovement().y, HOP), away.z);
		// The ground would otherwise slow them down before they leave it.
		small.setOnGround(false);
		// Their own game moves them, so it has to hear about it.
		small.hurtMarked = true;
	}
}
