package shrinkbeyond.depth;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.size.TinySize;

/** Where players end up in each of the small worlds. The same spot always leads to about the same place, so friends stay together. */
final class Arrivals {
	private static final int MOST_CLIMBS = 5;
	/** How many pixels of the real world fit next to each other before the gap starts over. */
	private static final int PIXELS_WIDE = GapMaterials.WIDTH / GapGenerator.PIXEL;

	private Arrivals() {
	}

	static Vec3 find(ServerLevel level, Depth depth, ServerPlayer player) {
		return switch (depth) {
			case GAP -> onPixel(level, player);
			case MICROBES -> openWater(level, player);
			case ATOMS -> onBall(player);
			case INSIDE -> player.position().with(Direction.Axis.Y, 128.0);
			case STRINGS -> onString(player);
			case MARBLES, FOAM -> onHighestBall(level, player.blockPosition());
			case NUMBERS -> onGround(level, player.blockPosition());
			case WHITE -> betweenHoles(player);
		};
	}

	/** Exactly where the player already is, only that every pixel is a lot bigger now. */
	private static Vec3 onPixel(ServerLevel gap, ServerPlayer player) {
		Vec3 spot = abovePixel(gap, player);
		return spot.with(Direction.Axis.Y, onGround(gap, BlockPos.containing(spot)).y);
	}

	static Vec3 abovePixel(ServerLevel gap, ServerPlayer player) {
		int start = GapMaterials.get(gap).startOf(StandIn.of(materialBelow(player)));
		Vec3 pixels = player.position().scale(PixelGrid.SIZE);
		double x = start + Math.floorMod(Mth.floor(pixels.x), PIXELS_WIDE) * GapGenerator.PIXEL + onTop(pixels.x);
		// The other half is full of big bumps in older worlds.
		double z = (Math.floorMod(Mth.floor(pixels.z), GapMaterials.LENGTH) - GapMaterials.LENGTH) * GapGenerator.PIXEL + onTop(pixels.z);
		return new Vec3(x, GapGenerator.SURFACE + 1, z);
	}

	/** Nobody should arrive in the middle of a gap. */
	private static double onTop(double position) {
		double edge = GapGenerator.HALF_GAP + 2.5;
		return Math.clamp((position - Mth.floor(position)) * GapGenerator.PIXEL, edge, GapGenerator.PIXEL - edge);
	}

	/** The spot in the real world that belongs to where the player is in the gap. Far away from where they left it, if they walked a lot. */
	static Vec3 aboveGap(ServerPlayer player, ServerLevel level, Vec3 left) {
		double x = nearest(left.x * PixelGrid.SIZE, player.getX() / GapGenerator.PIXEL, PIXELS_WIDE) / PixelGrid.SIZE;
		double z = nearest(left.z * PixelGrid.SIZE, player.getZ() / GapGenerator.PIXEL, GapMaterials.LENGTH) / PixelGrid.SIZE;
		Vec3 spot = new Vec3(x, left.y, z);
		AABB space = player.getDefaultDimensions(Pose.STANDING).scale((float) TinySize.SPECK_SCALE).makeBoundingBox(spot).deflate(1.0E-5);
		boolean safe = level.noCollision(space) && !level.noCollision(space.move(0.0, -TinySize.SPECK_SCALE, 0.0));
		return safe ? spot : left;
	}

	/** The spot itself when there is room for a body of this size, or else the closest one with room. */
	static Vec3 free(ServerPlayer player, ServerLevel level, Vec3 spot, double scale) {
		EntityDimensions size = player.getDefaultDimensions(Pose.STANDING).scale((float) scale);
		// What is not loaded yet would count as empty.
		BlockPos.betweenClosedStream(AABB.ofSize(spot, 12.0, 0.0, 12.0)).forEach(level::getChunk);
		if (level.noCollision(player, size.makeBoundingBox(spot).deflate(1.0E-5 * scale))) {
			return spot;
		}
		Vec3 middle = spot.add(0.0, size.height() / 2.0, 0.0);
		for (double reach : new double[] {1.5, 5.0}) {
			Optional<Vec3> found = level.findFreePosition(
				player, Shapes.create(AABB.ofSize(middle, 2 * reach, 2 * reach, 2 * reach)), middle, size.width(), size.height(), size.width()
			);
			if (found.isPresent()) {
				return found.get().add(0.0, -size.height() / 2.0, 0.0);
			}
		}
		// Buried deep. Up is the way out.
		Vec3 up = new Vec3(spot.x, Math.floor(spot.y) + 1.0, spot.z);
		while (up.y <= level.getMaxY() && !level.noCollision(player, size.makeBoundingBox(up))) {
			up = up.add(0.0, 1.0, 0.0);
		}
		return up;
	}

	/** The number closest to a position among all that only differ from the other one by whole rounds. */
	private static double nearest(double position, double other, int round) {
		return other + Math.round((position - other) / round) * (double) round;
	}

	private static BlockState materialBelow(ServerPlayer player) {
		Vec3 feet = player.position().add(0.0, -0.01, 0.0);
		BlockPos pos = BlockPos.containing(feet);
		PixelGrid grid = Pixels.read(player.level(), pos);
		Vec3 inside = feet.subtract(Vec3.atLowerCornerOf(pos)).scale(PixelGrid.SIZE);
		BlockState material = grid == null ? player.level().getBlockState(pos) : grid.get((int) inside.x, (int) inside.y, (int) inside.z);
		return material.isAir() ? Blocks.STONE.defaultBlockState() : material;
	}

	/** Close to the ceiling, so there is something to see below. */
	private static Vec3 openWater(ServerLevel level, ServerPlayer player) {
		for (BlockPos column : BlockPos.spiralAround(player.blockPosition().atY(0), 24, Direction.EAST, Direction.SOUTH)) {
			for (int y = 96; y > 30; y--) {
				BlockPos pos = column.atY(y);
				if (BlockPos.betweenClosedStream(pos.offset(-2, -8, -2), pos.offset(2, 2, 2)).allMatch(near -> level.getBlockState(near).is(Blocks.WATER))) {
					return Vec3.atBottomCenterOf(pos);
				}
			}
		}
		return player.position().with(Direction.Axis.Y, 64.0);
	}

	/** On top of a ball you can climb into. */
	private static Vec3 onBall(ServerPlayer player) {
		int layer = 5;
		int cubeX = player.getBlockX() >> 5;
		int cubeZ = player.getBlockZ() >> 5;
		Ball best = null;
		for (BlockPos cube : BlockPos.spiralAround(new BlockPos(cubeX, layer, cubeZ), 6, Direction.EAST, Direction.SOUTH)) {
			Ball ball = Ball.at(cube.getX(), cube.getY(), cube.getZ());
			if (ball != null && ball.hole() && ball.radius() > 7) {
				best = ball;
				break;
			}
		}
		return best == null ? player.position().with(Direction.Axis.Y, 160.0) : new Vec3(best.centre().x, best.top(), best.centre().z + 3.5);
	}

	private static Vec3 onString(ServerPlayer player) {
		double[] spot = StringGenerator.standOn(player.getX(), player.getZ());
		return new Vec3(Mth.floor(player.getX()) + 0.5, spot[0], spot[1]);
	}

	/** The valleys between the balls are so narrow that there is nothing to see but the next ball. */
	private static Vec3 onHighestBall(ServerLevel level, BlockPos pos) {
		Vec3 highest = onGround(level, pos);
		for (int i = 0; i < MOST_CLIMBS; i++) {
			BlockPos middle = BlockPos.containing(highest);
			Vec3 before = highest;
			for (BlockPos column : BlockPos.betweenClosed(middle.offset(-12, 0, -12), middle.offset(12, 0, 12))) {
				Vec3 spot = onGround(level, column);
				highest = spot.y > highest.y ? spot : highest;
			}
			if (highest == before) {
				break;
			}
		}
		return highest;
	}

	private static Vec3 onGround(ServerLevel level, BlockPos pos) {
		level.getChunk(pos);
		return Vec3.atBottomCenterOf(level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, pos));
	}

	/** The glowing holes are just close enough to see a bit of their light. */
	private static Vec3 betweenHoles(ServerPlayer player) {
		double x = Math.round(player.getX() / WhiteGenerator.CELL) * (double) WhiteGenerator.CELL;
		double z = Math.round(player.getZ() / WhiteGenerator.CELL) * (double) WhiteGenerator.CELL;
		return new Vec3(x, WhiteGenerator.FLOOR + 1, z);
	}
}
