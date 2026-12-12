package shrinkbeyond.client;

import net.minecraft.core.Direction;

/** Where things are on one side of a block, looking at it from outside: how far to the right, how far up and how deep. */
final class Sides {
	private Sides() {
	}

	static float x(Direction side, float right, float depth) {
		return switch (side) {
			case UP, DOWN, SOUTH -> right;
			case NORTH -> 1.0F - right;
			case EAST -> 1.0F - depth;
			case WEST -> depth;
		};
	}

	static float y(Direction side, float up, float depth) {
		return switch (side) {
			case UP -> 1.0F - depth;
			case DOWN -> depth;
			default -> up;
		};
	}

	static float z(Direction side, float right, float up, float depth) {
		return switch (side) {
			case UP -> 1.0F - up;
			case DOWN -> up;
			case EAST -> 1.0F - right;
			case WEST -> right;
			case SOUTH -> 1.0F - depth;
			case NORTH -> depth;
		};
	}

	static float right(Direction side, float x, float z) {
		return switch (side) {
			case UP, DOWN, SOUTH -> x;
			case NORTH -> 1.0F - x;
			case EAST -> 1.0F - z;
			case WEST -> z;
		};
	}

	static float up(Direction side, float y, float z) {
		return switch (side) {
			case UP -> 1.0F - z;
			case DOWN -> z;
			default -> y;
		};
	}

	static float depth(Direction side, float x, float y, float z) {
		float at = (float) side.getAxis().choose(x, y, z);
		return side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.0F - at : at;
	}
}
