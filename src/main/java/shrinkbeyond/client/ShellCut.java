package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.client.resources.model.sprite.SpriteGetter;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.pixel.PixelGrid;

/**
 * Chests, shulker boxes, pots and the writing on signs are drawn fresh every frame, not as part of the chunk. This takes
 * the holes out of them as they are drawn, face by face and letter by letter, so they keep their own look.
 */
public final class ShellCut {
	private static final int STEPS = 128;
	/** What chests and shulker boxes are made of. */
	private static final List<String> PARTS = List.of("base", "bottom", "lid", "lock");

	/** The one being drawn right now, when it has holes or is open. */
	@Nullable
	private static ShellCut current;

	/** Whether what is drawn at a spot is still there, in pixels from the corner of the block. */
	public interface Left {
		boolean at(float x, float y, float z);
	}

	/** Added to what the game remembers of a block entity until it is drawn. */
	public interface Holder {
		@Nullable
		Left shrinkbeyond$left();

		void shrinkbeyond$setLeft(@Nullable Left left);
	}

	/** Back from the screen to the corner of the block. */
	private final Matrix4f toBlock;
	private final Left left;

	private ShellCut(Matrix4f toBlock, Left left) {
		this.toBlock = toBlock;
		this.left = left;
	}

	/** Looks up what is left of a block before it is drawn. */
	public static void remember(BlockEntity entity, BlockEntityRenderState state) {
		BlockState block = entity.getBlockState();
		if (entity.getLevel() == null || !Shells.isChanged(entity.getLevel(), entity.getBlockPos(), block)) {
			return;
		}
		((Holder) state).shrinkbeyond$setLeft(Shells.isSign(block) ? board(block, Shells.dug(entity))
			: walls(PixelGrid.of(Shells.material(block), TinyShapes.normal(block)), Shells.pixels(entity.getLevel(), entity.getBlockPos(), block)));
	}

	/** Call before a block entity is drawn, with the pose still at the corner of its block. */
	public static void begin(BlockEntityRenderState state, PoseStack pose) {
		Left left = ((Holder) state).shrinkbeyond$left();
		current = left == null ? null : new ShellCut(new Matrix4f(pose.last().pose()).invert(), left);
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
	static Left board(BlockState sign, BitSet dug) {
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

	/** A texture that takes the holes out of everything that is drawn with it. */
	public static UvMapping cut(UvMapping texture) {
		ShellCut cut = current;
		if (cut == null) {
			return texture;
		}
		return new UvMapping() {
			@Override
			public float getU(float offset) {
				return texture.getU(offset);
			}

			@Override
			public float getV(float offset) {
				return texture.getV(offset);
			}

			@Override
			public VertexConsumer wrap(VertexConsumer buffer) {
				return cut.new Cutter(texture.wrap(buffer));
			}
		};
	}

	/**
	 * Draws a model with a lid the way the game does, with the holes taken out.
	 *
	 * @param whole the parts that stay whole, since they are not where their holes are
	 */
	public static void drawWithLid(
		SubmitNodeCollector drawing, Model<Float> model, float open, PoseStack pose, int light, int overlay, SpriteId texture, SpriteGetter sprites,
		Set<String> whole
	) {
		UvMapping normal = sprites.get(texture);
		UvMapping cut = cut(normal);
		drawing.submitCustomGeometry(pose, texture.renderType(model.renderType()), (at, buffer) -> {
			PoseStack own = new PoseStack();
			own.last().set(at);
			model.setupAnim(open);
			VertexConsumer wholeBuffer = normal.wrap(buffer);
			VertexConsumer cutBuffer = cut.wrap(buffer);
			for (String name : PARTS) {
				if (model.root().hasChild(name)) {
					model.root().getChild(name).render(own, whole.contains(name) ? wholeBuffer : cutBuffer, light, overlay);
				}
			}
		});
	}

	/** Draws a line of writing without the letters that were dug away, each by where its middle is. */
	public static void write(
		Font font, FormattedCharSequence line, float x, float y, PoseStack pose, BiConsumer<FormattedCharSequence, Float> draw
	) {
		ShellCut cut = current;
		if (cut == null) {
			draw.accept(line, x);
			return;
		}
		Matrix4f toBlock = new Matrix4f(cut.toBlock).mul(pose.last().pose());
		List<FormattedCharSequence> run = new ArrayList<>();
		float[] at = {x, x};
		line.accept((index, style, letter) -> {
			FormattedCharSequence one = FormattedCharSequence.codepoint(letter, style);
			float width = font.getSplitter().stringWidth(one);
			Vector3f spot = toBlock.transformPosition(at[0] + width / 2.0F, y + font.lineHeight / 2.0F, 0.0F, new Vector3f()).mul(PixelGrid.SIZE);
			if (cut.left.at(spot.x, spot.y, spot.z)) {
				run.add(one);
			} else {
				finish(run, at, draw);
				at[1] = at[0] + width;
			}
			at[0] += width;
			return true;
		});
		finish(run, at, draw);
	}

	private static void finish(List<FormattedCharSequence> run, float[] at, BiConsumer<FormattedCharSequence, Float> draw) {
		if (!run.isEmpty()) {
			draw.accept(FormattedCharSequence.composite(List.copyOf(run)), at[1]);
			run.clear();
		}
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

		// Models are drawn one whole corner at a time, so none of these are used.

		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			this.out.addVertex(x, y, z);
			return this;
		}

		@Override
		public VertexConsumer setColor(int red, int green, int blue, int alpha) {
			this.out.setColor(red, green, blue, alpha);
			return this;
		}

		@Override
		public VertexConsumer setColor(int color) {
			this.out.setColor(color);
			return this;
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			this.out.setUv(u, v);
			return this;
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			this.out.setUv1(u, v);
			return this;
		}

		@Override
		public VertexConsumer setUv2(int u, int v) {
			this.out.setUv2(u, v);
			return this;
		}

		@Override
		public VertexConsumer setUv3(float u, float v) {
			this.out.setUv3(u, v);
			return this;
		}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			this.out.setNormal(x, y, z);
			return this;
		}

		@Override
		public VertexConsumer setLineWidth(float width) {
			this.out.setLineWidth(width);
			return this;
		}
	}
}
