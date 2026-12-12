package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.IntUnaryOperator;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.FastColor;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * Draws blocks that are made out of many small faces. The game looks at all the blocks around for every single face,
 * which takes far too long for the thousands of little walls in a tree. Here it does that once for each side of the
 * block, by letting it light one big face, and the small ones take their light from there. That also keeps what is left
 * of a dug block from changing with every pixel, since light is spread evenly over each face the game draws.
 */
public final class SmoothLight {
	private static final float EDGE = 1.0E-4F;
	/** The position and the place on the texture, among the eight numbers of a corner. */
	private static final int[] PLACED = {0, 1, 2, 4, 5};
	private static final BakedModel ON_SIDES = new Probe(0.0F);
	private static final BakedModel IN_MIDDLE = new Probe(0.5F);

	/** Has the game draw a model at the place of the block. */
	private final BiConsumer<BakedModel, VertexConsumer> game;
	private final PoseStack.Pose pose;
	private final VertexConsumer vertices;
	private final int overlay;
	/** Whether the game lights everything in this block like its sides, as it does for full blocks. */
	private final boolean full;
	private final Corners onSides;
	@Nullable
	private Corners inMiddle;
	private final Vector3f spot = new Vector3f();

	/** What is at the four corners of each side, in the order the game draws them: from the top left, down and around. */
	private static final class Corners implements VertexConsumer {
		private final float[][] shade = new float[6][];
		private final int[][] lights = new int[6][];

		@Override
		public void putBulkData(
			PoseStack.Pose pose, BakedQuad quad, float[] shade, float red, float green, float blue, float alpha, int[] lights, int overlay, boolean ownColor
		) {
			this.shade[quad.getDirection().ordinal()] = shade;
			this.lights[quad.getDirection().ordinal()] = lights;
		}

		boolean areKnown() {
			for (float[] side : this.shade) {
				if (side == null) {
					return false;
				}
			}
			return true;
		}

		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			return this;
		}

		@Override
		public VertexConsumer setColor(int red, int green, int blue, int alpha) {
			return this;
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			return this;
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			return this;
		}

		@Override
		public VertexConsumer setUv2(int u, int v) {
			return this;
		}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			return this;
		}
	}

	/** One big face on each side of the block, this far in from it. */
	private static final class Probe implements BakedModel {
		private final List<BakedQuad> quads = new ArrayList<>();

		Probe(float depth) {
			for (Direction side : Direction.values()) {
				int[] vertices = new int[32];
				for (int i = 0; i < 4; i++) {
					float right = i < 2 ? 0.0F : 1.0F;
					float up = i == 0 || i == 3 ? 1.0F : 0.0F;
					vertices[i * 8] = Float.floatToRawIntBits(Sides.x(side, right, depth));
					vertices[i * 8 + 1] = Float.floatToRawIntBits(Sides.y(side, up, depth));
					vertices[i * 8 + 2] = Float.floatToRawIntBits(Sides.z(side, right, up, depth));
				}
				this.quads.add(new BakedQuad(vertices, -1, side, null, true));
			}
		}

		@Override
		public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
			return side == null ? this.quads : List.of();
		}

		@Override
		public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data, @Nullable RenderType type) {
			return this.getQuads(state, side, random);
		}

		@Override
		public boolean useAmbientOcclusion() {
			return true;
		}

		@Override
		public boolean isGui3d() {
			return false;
		}

		@Override
		public boolean usesBlockLight() {
			return false;
		}

		@Override
		public boolean isCustomRenderer() {
			return false;
		}

		@Override
		public TextureAtlasSprite getParticleIcon() {
			throw new UnsupportedOperationException();
		}

		@Override
		public ItemOverrides getOverrides() {
			return ItemOverrides.EMPTY;
		}
	}

	/**
	 * A part of a bigger face, which is lit like that whole face. The corners are in the order the game draws them.
	 */
	static final class PartOf extends BakedQuad {
		private final float left;
		private final float bottom;
		private final float right;
		private final float top;

		PartOf(int[] vertices, Direction side, TextureAtlasSprite sprite, float left, float bottom, float right, float top) {
			super(vertices, -1, side, sprite, true);
			this.left = left;
			this.bottom = bottom;
			this.right = right;
			this.top = top;
		}

		/** How far over the whole face this is, from 0 on its left to 1. */
		float across(float at) {
			return (at - this.left) / (this.right - this.left);
		}

		float along(float at) {
			return (at - this.bottom) / (this.top - this.bottom);
		}
	}

	/** Makes everything as dark as the corners of the block are there, see {@link #inHoles}. */
	private record InHoles(VertexConsumer vertices, float[] shadow) implements VertexConsumer {
		@Override
		public void putBulkData(
			PoseStack.Pose pose, BakedQuad quad, float[] shade, float red, float green, float blue, float alpha, int[] lights, int overlay, boolean ownColor
		) {
			float[] darker = new float[4];
			for (int i = 0; i < 4; i++) {
				darker[i] = shade[i] * this.at(
					SmoothLight.at(quad.getVertices(), i, 0), SmoothLight.at(quad.getVertices(), i, 1), SmoothLight.at(quad.getVertices(), i, 2)
				);
			}
			this.vertices.putBulkData(pose, quad, darker, red, green, blue, alpha, lights, overlay, ownColor);
		}

		private float at(float x, float y, float z) {
			float sum = 0.0F;
			for (int i = 0; i < 8; i++) {
				sum += this.shadow[i] * ((i & 1) == 0 ? 1.0F - x : x) * ((i >> 1 & 1) == 0 ? 1.0F - y : y) * (i >> 2 == 0 ? 1.0F - z : z);
			}
			return sum;
		}

		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			return this.vertices.addVertex(x, y, z);
		}

		@Override
		public VertexConsumer setColor(int red, int green, int blue, int alpha) {
			return this.vertices.setColor(red, green, blue, alpha);
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			return this.vertices.setUv(u, v);
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			return this.vertices.setUv1(u, v);
		}

		@Override
		public VertexConsumer setUv2(int u, int v) {
			return this.vertices.setUv2(u, v);
		}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			return this.vertices.setNormal(x, y, z);
		}
	}

	private SmoothLight(BiConsumer<BakedModel, VertexConsumer> game, PoseStack.Pose pose, VertexConsumer vertices, int overlay, boolean full) {
		this.game = game;
		this.pose = pose;
		this.vertices = vertices;
		this.overlay = overlay;
		this.full = full;
		this.onSides = this.look(ON_SIDES);
	}

	private Corners look(BakedModel probe) {
		Corners corners = new Corners();
		this.game.accept(probe, corners);
		return corners;
	}

	/**
	 * Has a look at the light around a block. Null when the game was changed to light blocks in a way this does not
	 * understand.
	 *
	 * @param game has the game draw a model at the place of the block
	 * @param full whether the block fills its whole space
	 */
	@Nullable
	public static SmoothLight around(BiConsumer<BakedModel, VertexConsumer> game, PoseStack.Pose pose, VertexConsumer vertices, int overlay, boolean full) {
		SmoothLight light = new SmoothLight(game, pose, vertices, overlay, full);
		return light.onSides.areKnown() ? light : null;
	}

	/** @param tints the colour for each tint index */
	public void draw(List<BakedQuad> quads, IntUnaryOperator tints) {
		int tint = -1;
		int color = 0xFFFFFF;
		for (BakedQuad quad : quads) {
			if (quad.getTintIndex() != tint) {
				tint = quad.getTintIndex();
				color = tint == -1 ? 0xFFFFFF : tints.applyAsInt(tint);
			}
			this.draw(quad, color);
		}
	}

	/**
	 * For what is in the holes of a block. The shadows on the outside reach into them and fade on the way in, or a hole in
	 * a dark corner would be brighter than the wall around it.
	 *
	 * @param open the sides that are in the open, one bit a direction
	 */
	public VertexConsumer inHoles(BlockAndTintGetter level, int open) {
		float[] shadow = new float[8];
		for (int i = 0; i < 8; i++) {
			int x = i & 1;
			int y = i >> 1 & 1;
			int z = i >> 2;
			for (Direction side : Direction.values()) {
				if ((open & 1 << side.ordinal()) != 0 && Sides.depth(side, x, y, z) == 0.0F) {
					float found = between(this.onSides.shade[side.ordinal()], Sides.right(side, x, z), Sides.up(side, y, z)) / level.getShade(side, true);
					shadow[i] = Math.max(shadow[i], Math.min(1.0F, found));
				}
			}
			shadow[i] = shadow[i] == 0.0F ? 1.0F : shadow[i];
		}
		return new InHoles(this.vertices, shadow);
	}

	private void draw(BakedQuad quad, int color) {
		Direction side = quad.getDirection();
		Corners corners = this.full || isOnSide(quad, side) ? this.onSides : this.inMiddle();
		float[] shade = corners.shade[side.ordinal()];
		int[] lights = corners.lights[side.ordinal()];
		if (!(quad instanceof PartOf part)) {
			this.put(quad, quad.getVertices(), color, shade, lights, null);
			return;
		}

		if (part.left > 0.0F || part.bottom > 0.0F || part.right < 1.0F || part.top < 1.0F) {
			float[] own = new float[4];
			int[] ownLights = new int[4];
			for (int i = 0; i < 4; i++) {
				float right = i < 2 ? part.left : part.right;
				float up = i == 0 || i == 3 ? part.top : part.bottom;
				own[i] = between(shade, right, up);
				ownLights[i] = between(lights, right, up);
			}
			shade = own;
			lights = ownLights;
		}
		this.split(part, part.getVertices(), color, shade, lights);
	}

	private Corners inMiddle() {
		if (this.inMiddle == null) {
			this.inMiddle = this.look(IN_MIDDLE);
		}
		return this.inMiddle;
	}

	private static boolean isOnSide(BakedQuad quad, Direction side) {
		int axis = side.getAxis().ordinal();
		float edge = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.0F : 0.0F;
		for (int i = 0; i < 4; i++) {
			if (Math.abs(at(quad.getVertices(), i, axis) - edge) > EDGE) {
				return false;
			}
		}
		return true;
	}

	/**
	 * The game draws a face as two triangles, and the light bends where they meet, from the top left to the bottom right.
	 * A part that lies across that line has to be cut so that it bends there too.
	 */
	private void split(PartOf part, int[] corners, int color, float[] shade, int[] lights) {
		Direction side = part.getDirection();
		float left = part.across(Sides.right(side, at(corners, 1, 0), at(corners, 1, 2)));
		float bottom = part.along(Sides.up(side, at(corners, 1, 1), at(corners, 1, 2)));
		float right = part.across(Sides.right(side, at(corners, 3, 0), at(corners, 3, 2)));
		float top = part.along(Sides.up(side, at(corners, 3, 1), at(corners, 3, 2)));
		boolean even = Math.abs(shade[0] + shade[2] - shade[1] - shade[3]) < 0.004F && lights[0] + lights[2] == lights[1] + lights[3];
		float from = Math.max(left, 1.0F - top);
		float to = Math.min(right, 1.0F - bottom);
		if (even || from >= to - EDGE || isSame(from, left) && isSame(to, right) && isSame(1.0F - from, top) && isSame(1.0F - to, bottom)) {
			this.put(part, corners, color, shade, lights, part);
			return;
		}
		// Cut all the way through, so that every corner of a piece meets the corners of the next ones.
		float[] columns = {left, from, to, right};
		float[] rows = {bottom, 1.0F - to, 1.0F - from, top};
		for (int column = 0; column < 3; column++) {
			for (int row = 0; row < 3; row++) {
				if (columns[column + 1] - columns[column] > EDGE && rows[row + 1] - rows[row] > EDGE) {
					this.put(part, cut(
						corners, (columns[column] - left) / (right - left), (rows[row] - bottom) / (top - bottom),
						(columns[column + 1] - left) / (right - left), (rows[row + 1] - bottom) / (top - bottom)
					), color, shade, lights, part);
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
				float start = at(corners, 1, value);
				piece[i * 8 + value] = Float.floatToRawIntBits(start + across * (at(corners, 2, value) - start) + along * (at(corners, 0, value) - start));
			}
		}
		return piece;
	}

	private static boolean isSame(float one, float other) {
		return Math.abs(one - other) < EDGE;
	}

	private void put(BakedQuad quad, int[] corners, int color, float[] shade, int[] lights, @Nullable PartOf part) {
		Direction side = quad.getDirection();
		Vector3f normal = this.pose.transformNormal(side.getStepX(), side.getStepY(), side.getStepZ(), new Vector3f());
		for (int i = 0; i < 4; i++) {
			float x = at(corners, i, 0);
			float y = at(corners, i, 1);
			float z = at(corners, i, 2);
			float right = Sides.right(side, x, z);
			float up = Sides.up(side, y, z);
			float bright = part == null ? between(shade, right, up) : folded(shade, part.across(right), part.along(up));
			int light = part == null ? between(lights, right, up) : folded(lights, part.across(right), part.along(up));
			int own = corners[i * 8 + 3];
			int glow = corners[i * 8 + 6];
			if (glow != 0) {
				light = Math.max(light & 0xFFFF, glow & 0xFFFF) | Math.max(light >>> 16, glow >>> 16) << 16;
			}
			this.pose.pose().transformPosition(x, y, z, this.spot);
			this.vertices.addVertex(
				this.spot.x, this.spot.y, this.spot.z,
				FastColor.ARGB32.color(
					255, colored(own & 255, bright, color >> 16 & 255), colored(own >> 8 & 255, bright, color >> 8 & 255), colored(own >> 16 & 255, bright, color & 255)
				),
				at(corners, i, 4), at(corners, i, 5), this.overlay, light, normal.x, normal.y, normal.z
			);
		}
	}

	private static int colored(int own, float bright, int tint) {
		return Math.clamp((int) (own * bright * (tint / 255.0F)), 0, 255);
	}

	private static float at(int[] vertices, int corner, int value) {
		return Float.intBitsToFloat(vertices[corner * 8 + value]);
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
