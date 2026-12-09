package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.BitSet;
import net.minecraft.util.FastColor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.pixel.PixelGrid;

/**
 * Chests, shulker boxes, pots and signs are drawn fresh every frame, not as part of the chunk. This takes the holes
 * out of them as they are drawn, face by face and letter by letter, so they keep their own look.
 */
public final class ShellCut {
	private static final int STEPS = 128;

	/** The one being drawn right now, when it has holes or is open. */
	@Nullable
	private static ShellCut current;

	/** Whether what is drawn at a spot is still there, in pixels from the corner of the block. */
	private interface Left {
		boolean at(float x, float y, float z);
	}

	/** Back from the screen to the corner of the block. */
	private final Matrix4f toBlock;
	private final Left left;
	/** Letters on a sign come one corner at a time, and are cut as well. */
	private final boolean letters;

	private ShellCut(Matrix4f toBlock, Left left, boolean letters) {
		this.toBlock = toBlock;
		this.left = left;
		this.letters = letters;
	}

	/** Call before a block entity is drawn, with the pose still at the corner of its block. */
	public static void begin(BlockEntity entity, PoseStack pose) {
		current = null;
		if (entity.getLevel() == null || !Shells.isChanged(entity.getLevel(), entity.getBlockPos(), entity.getBlockState())) {
			return;
		}
		BlockState state = entity.getBlockState();
		boolean sign = Shells.isSign(state);
		Left left = sign ? board(state, Shells.dug(entity))
			: walls(PixelGrid.of(Shells.material(state), TinyShapes.normal(state)), Shells.pixels(entity.getLevel(), entity.getBlockPos(), state));
		current = new ShellCut(new Matrix4f(pose.last().pose()).invert(), left, sign);
	}

	private static Left walls(PixelGrid solid, PixelGrid pixels) {
		return (x, y, z) -> {
			int px = (int) Math.floor(x);
			int py = (int) Math.floor(y);
			int pz = (int) Math.floor(z);
			// What sticks out, like a lock, was never part of the walls.
			return ((px | py | pz) & ~15) != 0 || !solid.isFilled(px, py, pz) || pixels.isFilled(px, py, pz);
		};
	}

	/**
	 * A board is drawn a little thinner and taller than its pixels, so what counts is how high and how far along it
	 * something is, and on which side.
	 */
	private static Left board(BlockState sign, BitSet dug) {
		// Quarter pixels along the board, for every height, on the back and on the front.
		BitSet[] gone = {new BitSet(), new BitSet()};
		dug.stream().forEach(index -> {
			double x = (index & 15) + 0.5;
			double z = (index >> 4 & 15) + 0.5;
			double at = Shells.along(sign, x, z);
			for (int step = quarter(at - 0.5); step < quarter(at + 0.5); step++) {
				gone[Shells.isFront(sign, x, z) ? 1 : 0].set((index >> 8) * STEPS + step);
			}
		});
		return (x, y, z) -> {
			int height = Math.clamp((int) Math.floor(y), 0, 15);
			return !gone[Shells.isFront(sign, x, z) ? 1 : 0].get(height * STEPS + quarter(Shells.along(sign, x, z)));
		};
	}

	private static int quarter(double along) {
		return Math.clamp((int) Math.floor(along * 4.0) + STEPS / 2, 0, STEPS - 1);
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

		/** Looks right behind the middle of a piece. */
		private boolean isThere(Corner middle, float nx, float ny, float nz) {
			Vector3f spot = ShellCut.this.toBlock.transformPosition(middle.x, middle.y, middle.z, new Vector3f()).mul(PixelGrid.SIZE);
			return ShellCut.this.left.at(spot.x - nx * 0.5F, spot.y - ny * 0.5F, spot.z - nz * 0.5F);
		}

		// Models are drawn one whole corner at a time. Letters are built up call by call, ending with their light.

		private final Corner[] letter = new Corner[4];
		private final int[] colors = new int[4];
		private final int[] lights = new int[8];
		private int letterCorners;

		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			if (!ShellCut.this.letters) {
				return this.out.addVertex(x, y, z);
			}
			this.letter[this.letterCorners] = new Corner(x, y, z, 0.0F, 0.0F);
			return this;
		}

		@Override
		public VertexConsumer setColor(int red, int green, int blue, int alpha) {
			if (!ShellCut.this.letters) {
				return this.out.setColor(red, green, blue, alpha);
			}
			this.colors[this.letterCorners] = FastColor.ARGB32.color(alpha, red, green, blue);
			return this;
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			if (!ShellCut.this.letters) {
				return this.out.setUv(u, v);
			}
			Corner corner = this.letter[this.letterCorners];
			this.letter[this.letterCorners] = new Corner(corner.x, corner.y, corner.z, u, v);
			return this;
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			return ShellCut.this.letters ? this : this.out.setUv1(u, v);
		}

		@Override
		public VertexConsumer setUv2(int u, int v) {
			if (!ShellCut.this.letters) {
				return this.out.setUv2(u, v);
			}
			this.lights[this.letterCorners * 2] = u;
			this.lights[this.letterCorners * 2 + 1] = v;
			if (++this.letterCorners == 4) {
				this.letterCorners = 0;
				Corner middle = this.letter[0].towards(this.letter[2], 0.5F);
				if (this.isThere(middle, 0.0F, 0.0F, 0.0F)) {
					for (int i = 0; i < 4; i++) {
						Corner corner = this.letter[i];
						this.out.addVertex(corner.x, corner.y, corner.z).setColor(this.colors[i]).setUv(corner.u, corner.v)
							.setUv2(this.lights[i * 2], this.lights[i * 2 + 1]);
					}
				}
			}
			return this;
		}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			return ShellCut.this.letters ? this : this.out.setNormal(x, y, z);
		}
	}
}
