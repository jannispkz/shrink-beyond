package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.QuadInstance;
import java.util.List;
import net.minecraft.client.renderer.block.BlockModelLighter;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3fc;

/**
 * Draws blocks that are made out of many small faces. The game looks at all the blocks around for every single face,
 * which takes far too long for the thousands of little walls in a tree. Here it does that once for each side of the
 * block, by letting it light one big face, and the small ones take their light from there. That also keeps what is left
 * of a dug block from changing with every pixel, since light is spread evenly over each face the game draws.
 */
final class SmoothLight {
	private static final float EDGE = 1.0E-4F;
	/** The game counts shadows in steps of one 255th, so sums of four corners can be off by a bit. */
	private static final float EVEN = 3.5F / 255.0F;
	/** The position and the place on the texture, among the numbers of a corner. */
	private static final int[] PLACED = {0, 1, 2, Quads.U, Quads.V};
	private static final BakedQuad[] ON_SIDES = probe(0.0F);
	private static final BakedQuad[] IN_MIDDLE = probe(0.5F);

	private final Canvas canvas;
	/** What the block is for the light. Not always what it is in the world. */
	private final BlockState state;
	/** Whether the game lights everything in this block like its sides, as it does for full blocks. */
	private final boolean full;
	private final QuadInstance drawn = new QuadInstance();
	private final Corners onSides;
	@Nullable
	private Corners inMiddle;

	/** What is at the four corners of each side, in the order the game draws them: from the top left, down and around. */
	private static final class Corners {
		private final float[][] shade = new float[6][4];
		private final int[][] lights = new int[6][4];
	}

	/** @param full whether the block fills its whole space */
	SmoothLight(Canvas canvas, BlockState state, boolean full) {
		this.canvas = canvas;
		this.state = state;
		this.full = full;
		this.onSides = this.look(ON_SIDES);
	}

	/** One big face on each side of the block, this far in from it. */
	private static BakedQuad[] probe(float depth) {
		BakedQuad[] faces = new BakedQuad[6];
		for (Direction side : Direction.values()) {
			int[] corners = new int[4 * Quads.CORNER];
			for (int i = 0; i < 4; i++) {
				float right = i < 2 ? 0.0F : 1.0F;
				float up = i == 0 || i == 3 ? 1.0F : 0.0F;
				Quads.set(corners, i, 0, Sides.x(side, right, depth));
				Quads.set(corners, i, 1, Sides.y(side, up, depth));
				Quads.set(corners, i, 2, Sides.z(side, right, up, depth));
				corners[i * Quads.CORNER + Quads.COLOR] = -1;
			}
			faces[side.ordinal()] = Quads.of(corners, side, new BakedQuad.MaterialInfo(null, null, null, null, null, -1, null, 0));
		}
		return faces;
	}

	private Corners look(BakedQuad[] probe) {
		Corners corners = new Corners();
		for (int side = 0; side < 6; side++) {
			if (this.canvas.smooth()) {
				this.canvas.lighter().prepareQuadAmbientOcclusion(this.canvas.level(), this.state, this.canvas.pos(), probe[side], this.drawn);
			} else {
				this.canvas.lighter().prepareQuadFlat(
					this.canvas.level(), this.state, this.canvas.pos(), BlockModelLighter.CHECK_LIGHT, probe[side], this.drawn
				);
			}
			HoleLight.shineOn(probe[side], this.drawn, this.canvas.level(), this.canvas.pos());
			for (int i = 0; i < 4; i++) {
				corners.shade[side][i] = this.drawn.getBrightness(i) / 255.0F;
				corners.lights[side][i] = this.drawn.getLightCoords(i);
			}
		}
		return corners;
	}

	void draw(List<BakedQuad> quads) {
		int tint = -1;
		int color = -1;
		for (BakedQuad quad : quads) {
			if (quad.materialInfo().tintIndex() != tint) {
				tint = quad.materialInfo().tintIndex();
				color = tint == -1 ? -1 : this.canvas.tints().applyAsInt(tint);
			}
			this.draw(quad, color);
		}
	}

	/**
	 * How dark it is at the corners of the block, by whether they are on its east, upper and south side. For what is in
	 * the holes of a block: the shadows on the outside reach into them and fade on the way in, or a hole in a dark corner
	 * would be brighter than the wall around it.
	 *
	 * @param open the sides that are in the open, one bit a direction
	 */
	float[] inHoles(int open) {
		float[] shadow = new float[8];
		for (int i = 0; i < 8; i++) {
			int x = i & 1;
			int y = i >> 1 & 1;
			int z = i >> 2;
			for (Direction side : Direction.values()) {
				if ((open & 1 << side.ordinal()) != 0 && Sides.depth(side, x, y, z) == 0.0F) {
					float found = between(this.onSides.shade[side.ordinal()], Sides.right(side, x, z), Sides.up(side, y, z))
						/ this.canvas.level().cardinalLighting().byFace(side);
					shadow[i] = Math.max(shadow[i], Math.min(1.0F, found));
				}
			}
			shadow[i] = shadow[i] == 0.0F ? 1.0F : shadow[i];
		}
		return shadow;
	}

	/** Makes a face as dark as the corners of the block are there, see {@link #inHoles}. */
	static void darken(float[] shadow, BakedQuad quad, QuadInstance corners) {
		for (int i = 0; i < 4; i++) {
			Vector3fc spot = quad.position(i);
			float sum = 0.0F;
			for (int j = 0; j < 8; j++) {
				sum += shadow[j] * ((j & 1) == 0 ? 1.0F - spot.x() : spot.x()) * ((j >> 1 & 1) == 0 ? 1.0F - spot.y() : spot.y())
					* (j >> 2 == 0 ? 1.0F - spot.z() : spot.z());
			}
			corners.setBrightness(i, (short) (corners.getBrightness(i) * sum));
		}
	}

	private void draw(BakedQuad quad, int color) {
		Direction side = quad.direction();
		Corners corners = this.full || isOnSide(quad, side) ? this.onSides : this.inMiddle();
		float[] shade = corners.shade[side.ordinal()];
		int[] lights = corners.lights[side.ordinal()];
		Look look = Look.of(quad);
		Look.Whole whole = look == null ? null : look.whole();
		if (whole == null) {
			this.put(quad, color, shade, lights, null);
			return;
		}

		if (whole.left() > 0.0F || whole.bottom() > 0.0F || whole.right() < 1.0F || whole.top() < 1.0F) {
			float[] own = new float[4];
			int[] ownLights = new int[4];
			for (int i = 0; i < 4; i++) {
				float right = i < 2 ? whole.left() : whole.right();
				float up = i == 0 || i == 3 ? whole.top() : whole.bottom();
				own[i] = between(shade, right, up);
				ownLights[i] = between(lights, right, up);
			}
			shade = own;
			lights = ownLights;
		}
		this.split(quad, whole, color, shade, lights);
	}

	private Corners inMiddle() {
		if (this.inMiddle == null) {
			this.inMiddle = this.look(IN_MIDDLE);
		}
		return this.inMiddle;
	}

	private static boolean isOnSide(BakedQuad quad, Direction side) {
		for (int i = 0; i < 4; i++) {
			Vector3fc spot = quad.position(i);
			if (Math.abs(Sides.depth(side, spot.x(), spot.y(), spot.z())) > EDGE) {
				return false;
			}
		}
		return true;
	}

	/**
	 * The game draws a face as two triangles, and the light bends where they meet, from the top left to the bottom right.
	 * A part that lies across that line has to be cut so that it bends there too.
	 */
	private void split(BakedQuad quad, Look.Whole whole, int color, float[] shade, int[] lights) {
		Direction side = quad.direction();
		Vector3fc start = quad.position1();
		Vector3fc end = quad.position3();
		float left = whole.across(Sides.right(side, start.x(), start.z()));
		float bottom = whole.along(Sides.up(side, start.y(), start.z()));
		float right = whole.across(Sides.right(side, end.x(), end.z()));
		float top = whole.along(Sides.up(side, end.y(), end.z()));
		boolean even = Math.abs(shade[0] + shade[2] - shade[1] - shade[3]) < EVEN && lights[0] + lights[2] == lights[1] + lights[3];
		float from = Math.max(left, 1.0F - top);
		float to = Math.min(right, 1.0F - bottom);
		if (even || from >= to - EDGE || isSame(from, left) && isSame(to, right) && isSame(1.0F - from, top) && isSame(1.0F - to, bottom)) {
			this.put(quad, color, shade, lights, whole);
			return;
		}
		// Cut all the way through, so that every corner of a piece meets the corners of the next ones.
		int[] corners = Quads.corners(quad);
		float[] columns = {left, from, to, right};
		float[] rows = {bottom, 1.0F - to, 1.0F - from, top};
		for (int column = 0; column < 3; column++) {
			for (int row = 0; row < 3; row++) {
				if (columns[column + 1] - columns[column] > EDGE && rows[row + 1] - rows[row] > EDGE) {
					int[] piece = cut(
						corners, (columns[column] - left) / (right - left), (rows[row] - bottom) / (top - bottom),
						(columns[column + 1] - left) / (right - left), (rows[row + 1] - bottom) / (top - bottom)
					);
					this.put(Quads.like(quad, piece, side), color, shade, lights, whole);
				}
			}
		}
	}

	/** A piece of a face, from 0 on its left and bottom to 1. */
	private static int[] cut(int[] corners, float left, float bottom, float right, float top) {
		int[] piece = corners.clone();
		for (int i = 0; i < 4; i++) {
			float across = i < 2 ? left : right;
			float along = i == 0 || i == 3 ? top : bottom;
			for (int value : PLACED) {
				float start = Quads.at(corners, 1, value);
				Quads.set(piece, i, value, start + across * (Quads.at(corners, 2, value) - start) + along * (Quads.at(corners, 0, value) - start));
			}
		}
		return piece;
	}

	private static boolean isSame(float one, float other) {
		return Math.abs(one - other) < EDGE;
	}

	private void put(BakedQuad quad, int color, float[] shade, int[] lights, @Nullable Look.Whole whole) {
		Direction side = quad.direction();
		for (int i = 0; i < 4; i++) {
			Vector3fc spot = quad.position(i);
			float right = Sides.right(side, spot.x(), spot.z());
			float up = Sides.up(side, spot.y(), spot.z());
			float bright = whole == null ? between(shade, right, up) : folded(shade, whole.across(right), whole.along(up));
			this.drawn.setBrightness(i, (short) Math.clamp(Math.round(bright * 255.0F), 0, 255));
			this.drawn.setLightCoords(i, whole == null ? between(lights, right, up) : folded(lights, whole.across(right), whole.along(up)));
		}
		this.drawn.setColor(color);
		Look.addTo(quad, this.drawn);
		this.canvas.draw(quad, this.drawn);
	}

	/** Smoothly between all four corners, as the game does it for faces that are smaller than the block. */
	private static float between(float[] corners, float right, float up) {
		return (1.0F - right) * (up * corners[0] + (1.0F - up) * corners[1]) + right * ((1.0F - up) * corners[2] + up * corners[3]);
	}

	private static int between(int[] corners, float right, float up) {
		if (corners[0] == corners[1] && corners[1] == corners[2] && corners[2] == corners[3]) {
			return corners[0];
		}
		return (int) (between(part(corners, 0), right, up) + 0.01F) | (int) (between(part(corners, 16), right, up) + 0.01F) << 16;
	}

	/** On one of two flat triangles, which is how a face of the game looks in between its corners. */
	private static float folded(float[] corners, float right, float up) {
		return right + up <= 1.0F
			? corners[1] + right * (corners[2] - corners[1]) + up * (corners[0] - corners[1])
			: corners[3] + (1.0F - right) * (corners[0] - corners[3]) + (1.0F - up) * (corners[2] - corners[3]);
	}

	private static int folded(int[] corners, float right, float up) {
		if (corners[0] == corners[1] && corners[1] == corners[2] && corners[2] == corners[3]) {
			return corners[0];
		}
		return Math.max(0, Math.round(folded(part(corners, 0), right, up))) | Math.max(0, Math.round(folded(part(corners, 16), right, up))) << 16;
	}

	/** Only the light of torches and the like, or only the light of the sky. */
	private static float[] part(int[] lights, int shift) {
		return new float[] {lights[0] >> shift & 0xFFFF, lights[1] >> shift & 0xFFFF, lights[2] >> shift & 0xFFFF, lights[3] >> shift & 0xFFFF};
	}
}
