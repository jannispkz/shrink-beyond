package shrinkbeyond.interact;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.size.TinySize;

/**
 * Slime, honey and pistons. All of these change how someone moves, which their own game decides, so everything here
 * runs on both sides. Speeds are given for a full size player and shrink with whoever it happens to, except for pistons.
 */
public final class Bounces {
	/** Every bounce on slime goes higher than the one before, up to a bit more than a block. */
	private static final double BOUNCE_GAIN = 1.8;
	private static final double BOUNCE_MOST = 2.0;
	private static final double HONEY_UP = 0.5;
	private static final double HONEY_SLIDE = 0.15;
	/** To someone tiny a piston is a hammer as big as a house, so how hard it hits does not shrink with them. */
	private static final double FLING_ALONG = 1.8;
	private static final double FLING_LIFT = 0.2;
	private static final double FLING_UP = 0.6;
	/** The part of a honey block you can bump into. */
	private static final AABB HONEY = new AABB(1.0 / 16, 0.0, 1.0 / 16, 15.0 / 16, 15.0 / 16, 15.0 / 16);

	private Bounces() {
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
		return PixelContact.touchesHoney(player.level(), reach) || BlockPos.betweenClosedStream(reach).anyMatch(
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
		Vec3 movement = player.getDeltaMovement();
		if (direction.getAxis() == Direction.Axis.Y) {
			player.setDeltaMovement(movement.x, direction.getStepY() * FLING_UP, movement.z);
		} else {
			player.setDeltaMovement(
				direction.getStepX() == 0 ? movement.x : direction.getStepX() * FLING_ALONG,
				Math.max(movement.y, FLING_LIFT),
				direction.getStepZ() == 0 ? movement.z : direction.getStepZ() * FLING_ALONG
			);
		}
		// The ground would otherwise slow them down before they leave it.
		player.setOnGround(false);
	}
}
