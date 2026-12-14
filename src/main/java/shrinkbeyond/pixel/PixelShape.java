package shrinkbeyond.pixel;

import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import it.unimi.dsi.fastutil.doubles.DoubleList;
import it.unimi.dsi.fastutil.doubles.DoubleRBTreeSet;
import it.unimi.dsi.fastutil.doubles.DoubleSortedSet;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;
import net.minecraft.world.phys.shapes.CubePointRange;
import net.minecraft.world.phys.shapes.DiscreteVoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** The solid shape of a pixel grid. Looking at it walks from pixel to pixel instead of testing thousands of boxes. */
final class PixelShape extends VoxelShape {
	private static final int SIZE = PixelGrid.SIZE;
	private final PixelGrid grid;

	PixelShape(PixelGrid grid, DiscreteVoxelShape filled) {
		super(filled);
		this.grid = grid;
	}

	/**
	 * The same grid, with the real shape of every little block that is not a whole cube.
	 *
	 * @param shapes the shape of each pixel, by its index
	 */
	static VoxelShape exact(IntFunction<VoxelShape> shapes) {
		List<DoubleSortedSet> edges = List.of(new DoubleRBTreeSet(), new DoubleRBTreeSet(), new DoubleRBTreeSet());
		for (int i = 0; i <= SIZE; i++) {
			for (DoubleSortedSet axis : edges) {
				axis.add((double) i / SIZE);
			}
		}
		forAllBoxes(shapes, (minX, minY, minZ, maxX, maxY, maxZ) -> {
			edges.get(0).addAll(DoubleList.of(minX, maxX));
			edges.get(1).addAll(DoubleList.of(minY, maxY));
			edges.get(2).addAll(DoubleList.of(minZ, maxZ));
		});

		double[] xs = edges.get(0).toDoubleArray();
		double[] ys = edges.get(1).toDoubleArray();
		double[] zs = edges.get(2).toDoubleArray();
		DiscreteVoxelShape filled = new BitSetDiscreteVoxelShape(xs.length - 1, ys.length - 1, zs.length - 1);
		forAllBoxes(shapes, (minX, minY, minZ, maxX, maxY, maxZ) -> {
			for (int x = Arrays.binarySearch(xs, minX); xs[x] < maxX; x++) {
				for (int y = Arrays.binarySearch(ys, minY); ys[y] < maxY; y++) {
					for (int z = Arrays.binarySearch(zs, minZ); zs[z] < maxZ; z++) {
						filled.fill(x, y, z);
					}
				}
			}
		});
		return new ExactShape(filled, xs, ys, zs);
	}

	private static void forAllBoxes(IntFunction<VoxelShape> shapes, Shapes.DoubleLineConsumer action) {
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			int x = i & 15;
			int y = i >> 8;
			int z = i >> 4 & 15;
			// Fences are higher than a block, but the block above has its own shape.
			shapes.apply(i).forAllBoxes((minX, minY, minZ, maxX, maxY, maxZ) -> action.consume(
				edge(x + minX), edge(y + minY), edge(z + minZ), edge(x + maxX), edge(y + maxY), edge(z + maxZ)
			));
		}
	}

	private static double edge(double pixels) {
		return Math.clamp(pixels / SIZE, 0.0, 1.0);
	}

	private static final class ExactShape extends VoxelShape {
		private final DoubleList xs;
		private final DoubleList ys;
		private final DoubleList zs;

		ExactShape(DiscreteVoxelShape filled, double[] xs, double[] ys, double[] zs) {
			super(filled);
			this.xs = DoubleArrayList.wrap(xs);
			this.ys = DoubleArrayList.wrap(ys);
			this.zs = DoubleArrayList.wrap(zs);
		}

		@Override
		public DoubleList getCoords(Direction.Axis axis) {
			return switch (axis) {
				case X -> this.xs;
				case Y -> this.ys;
				case Z -> this.zs;
			};
		}
	}

	@Override
	public DoubleList getCoords(Direction.Axis axis) {
		return new CubePointRange(SIZE);
	}

	@Override
	protected int findIndex(Direction.Axis axis, double position) {
		return Mth.floor(Math.clamp(position * SIZE, -1.0, SIZE));
	}

	@Nullable
	@Override
	public BlockHitResult clip(Vec3 from, Vec3 to, BlockPos pos) {
		Vec3 ray = to.subtract(from);
		if (ray.lengthSqr() < 1.0E-7) {
			return null;
		}

		double[] start = {(from.x - pos.getX()) * SIZE, (from.y - pos.getY()) * SIZE, (from.z - pos.getZ()) * SIZE};
		double[] step = {ray.x * SIZE, ray.y * SIZE, ray.z * SIZE};

		// Find where the ray enters and leaves the block.
		double enter = 0.0;
		double leave = 1.0;
		int side = -1;
		for (int axis = 0; axis < 3; axis++) {
			if (Math.abs(step[axis]) < 1.0E-12) {
				if (start[axis] < 0.0 || start[axis] >= SIZE) {
					return null;
				}
				continue;
			}
			double near = (step[axis] > 0.0 ? -start[axis] : SIZE - start[axis]) / step[axis];
			double far = (step[axis] > 0.0 ? SIZE - start[axis] : -start[axis]) / step[axis];
			if (near > enter) {
				enter = near;
				side = axis;
			}
			leave = Math.min(leave, far);
		}
		if (enter > leave) {
			return null;
		}

		int[] cell = new int[3];
		double[] next = new double[3];
		for (int axis = 0; axis < 3; axis++) {
			cell[axis] = Math.clamp(Mth.floor(start[axis] + step[axis] * enter), 0, SIZE - 1);
			double edge = step[axis] > 0.0 ? cell[axis] + 1 : cell[axis];
			next[axis] = Math.abs(step[axis]) < 1.0E-12 ? Double.MAX_VALUE : (edge - start[axis]) / step[axis];
		}

		double at = enter;
		while (true) {
			Pixel pixel = this.grid.pixel(cell[0], cell[1], cell[2]);
			if (!pixel.isAir() && !pixel.isWhole()) {
				BlockHitResult hit = clip(pixel, from, to, pos, new Vec3(cell[0], cell[1], cell[2]).scale(1.0 / SIZE).add(Vec3.atLowerCornerOf(pos)));
				if (hit != null) {
					return hit;
				}
			} else if (!pixel.isAir()) {
				if (side < 0) {
					return new BlockHitResult(from.add(ray.scale(0.001)), Direction.getApproximateNearest(ray.x, ray.y, ray.z).getOpposite(), pos, true);
				}
				Direction.AxisDirection facing = step[side] > 0.0 ? Direction.AxisDirection.NEGATIVE : Direction.AxisDirection.POSITIVE;
				Direction face = Direction.fromAxisAndDirection(Direction.Axis.VALUES[side], facing);
				return new BlockHitResult(from.add(ray.scale(at)), face, pos, false);
			}

			side = next[0] < next[1] ? (next[0] < next[2] ? 0 : 2) : (next[1] < next[2] ? 1 : 2);
			at = next[side];
			if (at > 1.0) {
				return null;
			}
			cell[side] += step[side] > 0.0 ? 1 : -1;
			if (cell[side] < 0 || cell[side] >= SIZE) {
				return null;
			}
			next[side] += 1.0 / Math.abs(step[side]);
		}
	}

	/** Looks at a little block that is not a whole cube. */
	@Nullable
	private static BlockHitResult clip(Pixel pixel, Vec3 from, Vec3 to, BlockPos pos, Vec3 corner) {
		BlockHitResult hit = pixel.shape().clip(from.subtract(corner).scale(SIZE), to.subtract(corner).scale(SIZE), BlockPos.ZERO);
		return hit == null ? null : new BlockHitResult(hit.getLocation().scale(1.0 / SIZE).add(corner), hit.getDirection(), pos, hit.isInside());
	}
}
