package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.pixel.PixelGrid;

/**
 * Chests, shulker boxes and pots are drawn fresh every frame, not as part of the chunk. This takes the holes out of
 * them as they are drawn, face by face, so they keep their own look.
 */
public final class ShellCut {
	/** The one being drawn right now, when it has holes or is open. */
	@Nullable
	private static ShellCut current;

	/** Back from the screen to the corner of the block. */
	private final Matrix4f toBlock;
	private final PixelGrid solid;
	private final PixelGrid left;

	private ShellCut(Matrix4f toBlock, PixelGrid solid, PixelGrid left) {
		this.toBlock = toBlock;
		this.solid = solid;
		this.left = left;
	}

	/** Call before a block entity is drawn, with the pose still at the corner of its block. */
	public static void begin(BlockEntity entity, PoseStack pose) {
		current = null;
		if (entity.getLevel() == null || !Shells.isChanged(entity.getLevel(), entity.getBlockPos(), entity.getBlockState())) {
			return;
		}
		BlockState state = entity.getBlockState();
		current = new ShellCut(
			new Matrix4f(pose.last().pose()).invert(),
			PixelGrid.of(Shells.material(state), TinyShapes.normal(state)),
			Shells.pixels(entity.getLevel(), entity.getBlockPos(), state)
		);
	}

	public static void end() {
		current = null;
	}

	public static boolean isActive() {
		return current != null;
	}

	/** The same buffer with the holes taken out of what goes into it. */
	public static VertexConsumer cut(VertexConsumer out) {
		return current == null ? out : current.new Cutter(out);
	}

	private record Corner(float x, float y, float z, float u, float v) {
		Corner towards(Corner other, float part) {
			return new Corner(
				this.x + (other.x - this.x) * part, this.y + (other.y - this.y) * part, this.z + (other.z - this.z) * part,
				this.u + (other.u - this.u) * part, this.v + (other.v - this.v) * part
			);
		}
	}

	/** Collects four corners, then draws the pixel sized pieces of that face that are still there. */
	private final class Cutter implements VertexConsumer {
		private final VertexConsumer out;
		private final Corner[] corners = new Corner[4];
		private int count;

		Cutter(VertexConsumer out) {
			this.out = out;
		}

		@Override
		public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
			this.corners[this.count++] = new Corner(x, y, z, u, v);
			if (this.count < 4) {
				return;
			}
			this.count = 0;
			int across = pieces(this.corners[0], this.corners[1]);
			int along = pieces(this.corners[0], this.corners[3]);
			for (int i = 0; i < across; i++) {
				for (int j = 0; j < along; j++) {
					float from = (float) i / across;
					float to = (float) (i + 1) / across;
					float low = (float) j / along;
					float high = (float) (j + 1) / along;
					if (!this.isThere(this.at((from + to) / 2, (low + high) / 2), nx, ny, nz)) {
						continue;
					}
					for (Corner corner : new Corner[] {this.at(from, low), this.at(to, low), this.at(to, high), this.at(from, high)}) {
						this.out.addVertex(corner.x, corner.y, corner.z, color, corner.u, corner.v, overlay, light, nx, ny, nz);
					}
				}
			}
		}

		private Corner at(float across, float along) {
			return this.corners[0].towards(this.corners[1], across).towards(this.corners[3].towards(this.corners[2], across), along);
		}

		private static int pieces(Corner from, Corner to) {
			float length = new Vector3f(to.x - from.x, to.y - from.y, to.z - from.z).length();
			return Math.max(1, Math.round(length * PixelGrid.SIZE));
		}

		/** Looks at the pixel right behind the middle of a piece. */
		private boolean isThere(Corner middle, float nx, float ny, float nz) {
			Vector3f spot = ShellCut.this.toBlock.transformPosition(middle.x, middle.y, middle.z, new Vector3f()).mul(PixelGrid.SIZE);
			int x = (int) Math.floor(spot.x - nx * 0.5F);
			int y = (int) Math.floor(spot.y - ny * 0.5F);
			int z = (int) Math.floor(spot.z - nz * 0.5F);
			if (((x | y | z) & ~15) != 0) {
				return true;
			}
			// What sticks out, like a lock, was never part of the walls.
			return !ShellCut.this.solid.isFilled(x, y, z) || ShellCut.this.left.isFilled(x, y, z);
		}

		// The game draws these models one whole corner at a time. Anything else goes through as it is.

		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			return this.out.addVertex(x, y, z);
		}

		@Override
		public VertexConsumer setColor(int red, int green, int blue, int alpha) {
			return this.out.setColor(red, green, blue, alpha);
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			return this.out.setUv(u, v);
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			return this.out.setUv1(u, v);
		}

		@Override
		public VertexConsumer setUv2(int u, int v) {
			return this.out.setUv2(u, v);
		}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			return this.out.setNormal(x, y, z);
		}
	}
}
