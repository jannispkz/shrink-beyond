package shrinkbeyond.interact;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import shrinkbeyond.size.TinySize;

/**
 * Slime, honey and pistons. All of these change how someone moves, which their own game decides, so everything here
 * runs on both sides. Speeds are given for a full size player and shrink with whoever it happens to.
 */
public final class Bounces {
	/** Every bounce on slime goes higher than the one before, up to a bit more than a block. */
	private static final double BOUNCE_GAIN = 1.8;
	private static final double BOUNCE_MOST = 2.0;
	private static final double HONEY_UP = 0.5;
	private static final double HONEY_SLIDE = 0.15;
	private static final double FLING_ALONG = 4.0;
	private static final double FLING_LIFT = 1.0;
	private static final double FLING_UP = 2.0;
	/** The part of a honey block you can bump into. */
	private static final AABB HONEY = new AABB(1.0 / 16, 0.0, 1.0 / 16, 15.0 / 16, 15.0 / 16, 15.0 / 16);

	/** Coming down after being thrown up does not hurt for this far, which is about as high as that gets. */
	private static final float SOFT_LANDING = 1.5F;
	private static final int LAUNCH_TICKS = 100;
	private static final String LAUNCHED_UNTIL = "shrinkbeyond.launched_until";

	private Bounces() {
	}

	static void register() {
		// Before the fall is made bigger for tiny players.
		MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGH, (LivingFallEvent event) -> {
			// Slime itself asks with no damage, which must not use up the soft landing.
			if (event.getEntity() instanceof Player player && event.getDamageMultiplier() > 0.0F && TinySize.isTiny(player)) {
				long left = player.getPersistentData().getLong(LAUNCHED_UNTIL) - player.level().getGameTime();
				if (left > 0 && left <= LAUNCH_TICKS) {
					event.setDistance(Math.max(0.0F, event.getDistance() - SOFT_LANDING));
					player.getPersistentData().remove(LAUNCHED_UNTIL);
				}
			}
		});
	}

	/** Remembers on the server that someone was thrown up, for the landing. */
	public static void launched(Player player) {
		if (!player.level().isClientSide) {
			player.getPersistentData().putLong(LAUNCHED_UNTIL, player.level().getGameTime() + LAUNCH_TICKS);
		}
	}

	/** Bounces a tiny player who landed on slime. False when slime should do what it always does. */
	public static boolean bounce(Entity entity) {
		if (!(entity instanceof Player player) || !TinySize.isTiny(player) || player.isSuppressingBounce()) {
			return false;
		}
		Vec3 movement = player.getDeltaMovement();
		double impact = -movement.y;
		// Standing still is a tiny fall every tick.
		if (impact <= player.getGravity() * 3.0) {
			return false;
		}
		double most = BOUNCE_MOST * TinySize.scaleOf(player);
		player.setDeltaMovement(movement.x, Math.max(impact, Math.min(impact * BOUNCE_GAIN, most)), movement.z);
		return true;
	}

	/** Whether someone is up against the side of a honey block. */
	public static boolean isOnHoney(Player player) {
		if (!TinySize.isTiny(player) || player.isSpectator() || player.getAbilities().flying || player.isPassenger()) {
			return false;
		}
		double near = player.getBbWidth() * 0.2;
		AABB reach = player.getBoundingBox().inflate(near, 0.0, near);
		return BlockPos.betweenClosedStream(reach).anyMatch(
			pos -> player.level().getBlockState(pos).is(Blocks.HONEY_BLOCK)
				&& reach.minY < pos.getY() + HONEY.maxY - 1.0E-5
				&& reach.intersects(HONEY.move(pos))
		);
	}

	/** Honey is sticky enough to walk up. Walking or jumping against it climbs, sneaking holds on. */
	public static void climbHoney(Player player, boolean pushing) {
		if (!isOnHoney(player)) {
			return;
		}
		double scale = TinySize.scaleOf(player);
		Vec3 movement = player.getDeltaMovement();
		if (pushing) {
			player.setDeltaMovement(movement.x, HONEY_UP * scale, movement.z);
		} else if (!player.onGround()) {
			player.setDeltaMovement(movement.x, player.isShiftKeyDown() ? 0.0 : Math.max(movement.y, -HONEY_SLIDE * scale), movement.z);
		}
		player.resetFallDistance();
	}

	/** A piston, or a block it moves, ran into someone. */
	public static void fling(Entity entity, Direction direction) {
		if (!(entity instanceof Player player) || !TinySize.isTiny(player) || player.getAbilities().flying || player.isPassenger()) {
			return;
		}
		double scale = TinySize.scaleOf(player);
		Vec3 movement = player.getDeltaMovement();
		if (direction.getAxis() == Direction.Axis.Y) {
			player.setDeltaMovement(movement.x, direction.getStepY() * FLING_UP * scale, movement.z);
		} else {
			player.setDeltaMovement(
				direction.getStepX() == 0 ? movement.x : direction.getStepX() * FLING_ALONG * scale,
				Math.max(movement.y, FLING_LIFT * scale),
				direction.getStepZ() == 0 ? movement.z : direction.getStepZ() * FLING_ALONG * scale
			);
		}
		// The ground would otherwise slow them down before they leave it.
		player.setOnGround(false);
		launched(player);
	}
}
