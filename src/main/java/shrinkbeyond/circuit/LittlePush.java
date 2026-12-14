package shrinkbeyond.circuit;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.size.TinySize;

/**
 * What little pistons do to whoever is in the way, as big ones do at normal size: they push, slime launches and honey
 * takes along whoever stands on it. The hidden world moves the pixels, which are only written back here, so the pushing
 * is done once all pixels of a tick are known. Otherwise a wall of four pixels would push four times as far.
 */
final class LittlePush {
	/** How fast slime sends someone off, the game's block a tick at the size of the machine. */
	private static final double LAUNCH = TinySize.TINY_SCALE;
	/** A little more than the pixel itself, so nobody ends up touching it again. */
	private static final double CLEAR = 0.01 * TinySize.TINY_SCALE;

	private static final List<Moved> MOVED = new ArrayList<>();

	/** A pixel that was just moved, where it now is. */
	private record Moved(ServerLevel level, PixelRegion to, Direction direction, BlockState state) {
	}

	/** How far someone has to go one way, and whether slime sends them on from there. */
	private static final class Push {
		double distance;
		boolean launch;
	}

	private LittlePush() {
	}

	static void moved(ServerLevel level, PixelRegion to, Direction direction, BlockState state) {
		MOVED.add(new Moved(level, to, direction, state));
	}

	static void clear() {
		MOVED.clear();
	}

	/** Moves everyone the pixels of this tick got to. */
	static void shove() {
		if (MOVED.isEmpty()) {
			return;
		}
		Map<Entity, Map<Direction, Push>> pushes = new LinkedHashMap<>();
		for (Moved moved : MOVED) {
			run(moved, pushes);
			stick(moved, pushes);
		}
		pushes.forEach((entity, ways) -> ways.forEach((direction, push) -> {
			move(entity, direction, push.distance);
			if (push.launch) {
				launch(entity, direction);
			}
		}));
		MOVED.clear();
	}

	private static Push push(Map<Entity, Map<Direction, Push>> pushes, Entity entity, Direction direction) {
		return pushes.computeIfAbsent(entity, key -> new LinkedHashMap<>()).computeIfAbsent(direction, key -> new Push());
	}

	private static List<Entity> inTheWay(ServerLevel level, AABB box) {
		return level.getEntities((Entity) null, box, entity -> !entity.isSpectator() && !entity.isPassenger()
			&& (entity instanceof ItemEntity || TinySize.isTiny(entity)));
	}

	/** Whoever the pixel ran into. */
	private static void run(Moved moved, Map<Entity, Map<Direction, Push>> pushes) {
		Vec3 corner = moved.to().box().getMinPosition();
		for (AABB part : Pixel.built(moved.state()).collision().toAabbs()) {
			AABB box = new AABB(
				part.minX / 16.0, part.minY / 16.0, part.minZ / 16.0, part.maxX / 16.0, part.maxY / 16.0, part.maxZ / 16.0
			).move(corner);
			for (Entity entity : inTheWay(moved.level(), box)) {
				Direction direction = moved.direction();
				AABB body = entity.getBoundingBox();
				double distance = direction.getAxisDirection() == Direction.AxisDirection.POSITIVE
					? box.max(direction.getAxis()) - body.min(direction.getAxis())
					: body.max(direction.getAxis()) - box.min(direction.getAxis());
				// Never further than the pixel itself went.
				distance = Math.min(distance, TinySize.TINY_SCALE) + CLEAR;
				Push push = push(pushes, entity, direction);
				push.distance = Math.max(push.distance, distance);
				push.launch |= moved.state().isSlimeBlock();
			}
		}
	}

	/** Honey going sideways takes along whoever stands on it. */
	private static void stick(Moved moved, Map<Entity, Map<Direction, Push>> pushes) {
		Direction direction = moved.direction();
		if (!moved.state().is(Blocks.HONEY_BLOCK) || !direction.getAxis().isHorizontal()) {
			return;
		}
		// Where it was, which is where they are standing.
		AABB from = moved.to().box().move(-direction.getStepX() * TinySize.TINY_SCALE, 0.0, -direction.getStepZ() * TinySize.TINY_SCALE);
		double top = from.minY + Pixel.built(moved.state()).collision().max(Direction.Axis.Y) / 16.0;
		AABB above = new AABB(from.minX, top - CLEAR, from.minZ, from.maxX, top + CLEAR, from.maxZ);
		for (Entity entity : inTheWay(moved.level(), above)) {
			if (Math.abs(entity.getY() - top) < CLEAR) {
				Push push = push(pushes, entity, direction);
				push.distance = Math.max(push.distance, TinySize.TINY_SCALE);
			}
		}
	}

	/** How far someone can go before a wall. What is doing the pushing is no wall, as it is already where they are. */
	private static double room(Entity entity, Direction.Axis axis, double wanted) {
		AABB body = entity.getBoundingBox();
		Vec3 way = Vec3.ZERO.relative(Direction.get(Direction.AxisDirection.POSITIVE, axis), wanted);
		List<VoxelShape> walls = new ArrayList<>();
		for (VoxelShape wall : entity.level().getBlockCollisions(entity, body.expandTowards(way))) {
			for (Moved moved : MOVED) {
				if (moved.level() == entity.level()) {
					wall = Shapes.join(wall, Shapes.create(moved.to().box()), BooleanOp.ONLY_FIRST);
				}
			}
			walls.add(wall);
		}
		return Shapes.collide(axis, body, walls, wanted);
	}

	private static void move(Entity entity, Direction direction, double distance) {
		double step = room(entity, direction.getAxis(), distance * direction.getAxisDirection().getStep());
		Vec3 to = entity.position().relative(Direction.get(Direction.AxisDirection.POSITIVE, direction.getAxis()), step);
		if (entity instanceof ServerPlayer player) {
			// Said as a step from wherever their own game has them, which lets them keep the speed they have.
			player.connection.teleport(new PositionMoveRotation(to.subtract(player.position()), Vec3.ZERO, 0.0F, 0.0F), Relative.ALL);
		} else {
			entity.setPos(to);
		}
	}

	private static void launch(Entity entity, Direction direction) {
		if (entity instanceof Player player && player.getAbilities().flying) {
			return;
		}
		Vec3 movement = entity.getDeltaMovement();
		entity.setDeltaMovement(
			direction.getStepX() == 0 ? movement.x : direction.getStepX() * LAUNCH,
			direction.getStepY() == 0 ? movement.y : direction.getStepY() * LAUNCH,
			direction.getStepZ() == 0 ? movement.z : direction.getStepZ() * LAUNCH
		);
		// The ground would otherwise slow them down before they leave it.
		entity.setOnGround(false);
		// Their own game moves them, so it has to hear about it.
		entity.syncVelocity = true;
		entity.needsSync = true;
	}
}
