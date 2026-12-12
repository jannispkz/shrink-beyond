package shrinkbeyond.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.BaseCoralPlantTypeBlock;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.GlowLichenBlock;
import net.minecraft.world.level.block.HangingRootsBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.MangroveRootsBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.ScaffoldingBlock;
import net.minecraft.world.level.block.SculkVeinBlock;
import net.minecraft.world.level.block.SporeBlossomBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WebBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.interact.Windows;

/**
 * Gives the flat see-through parts of a model real thickness. A sheet like a ladder or a cobweb becomes a slab, and the
 * windows of a door get sides. The sides are worked out from the texture, so every side of a pixel has the colour of
 * that pixel.
 */
public class ThickModel extends BakedModelWrapper<BakedModel> {
	/** Position, colour, texture, light and normal of one corner. */
	private static final int CORNER = 8;
	private static final int NORMAL = 7;
	private static final double NEAR = 0.001;
	private static final double PULLED = 0.05;
	/** How far apart the two faces of a door or trapdoor are. */
	private static final double PANEL = 3.0 / 16;

	/** What the faces of a block became, since the same faces are drawn for every block like it. */
	private final Map<List<BakedQuad>, List<BakedQuad>> thick = new ConcurrentHashMap<>();
	/** How thick a sheet gets, or 0 for a panel, which is thick already and only needs sides in its holes. */
	private final double thickness;
	/** Whether the faces are the walls of a block with nothing in it, like leaves, which each get depth on their own. */
	private final boolean shell;

	private ThickModel(BakedModel original, double pixels) {
		this(original, pixels, false);
	}

	private ThickModel(BakedModel original, double pixels, boolean shell) {
		super(original);
		this.thickness = pixels / 16;
		this.shell = shell;
	}

	/** The model for a common block that only gets its depth close up, or null for all others. */
	@Nullable
	static BakedModel closeUp(BlockState state, BakedModel model) {
		Block block = state.getBlock();
		if (block instanceof LeavesBlock || block instanceof MangroveRootsBlock) {
			return new ThickModel(model, 1, true);
		}
		boolean plant = block instanceof BushBlock || block instanceof SugarCaneBlock || block instanceof BaseCoralPlantTypeBlock
			|| block == Blocks.KELP || block == Blocks.KELP_PLANT || block instanceof HangingRootsBlock || block instanceof SporeBlossomBlock;
		return plant ? new ThickModel(model, 1) : null;
	}

	/** The model to use for a block: a thick one when it has flat parts, otherwise the model as it is. */
	static BakedModel of(BlockState state, BakedModel model) {
		Block block = state.getBlock();
		if (Windows.hasWindows(state)) {
			return new ThickModel(model, 0);
		}
		if (block instanceof TripWireBlock || block instanceof TripWireHookBlock) {
			return new ThickModel(model, 0.5);
		}
		boolean sheets = block instanceof LadderBlock || block instanceof ChainBlock || block instanceof LanternBlock || block instanceof ScaffoldingBlock
			|| block instanceof WebBlock || block instanceof VineBlock || block instanceof GlowLichenBlock || block instanceof SculkVeinBlock
			|| block instanceof BaseRailBlock || block instanceof PointedDripstoneBlock || block instanceof AmethystClusterBlock
			|| block == Blocks.CAVE_VINES || block == Blocks.CAVE_VINES_PLANT || block == Blocks.TWISTING_VINES || block == Blocks.TWISTING_VINES_PLANT
			|| block == Blocks.WEEPING_VINES || block == Blocks.WEEPING_VINES_PLANT;
		return sheets ? new ThickModel(model, 1) : model;
	}

	boolean isShell() {
		return this.shell;
	}

	@Override
	public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data, @Nullable RenderType type) {
		// The two faces of a sheet may be listed under different sides, so all of them are looked at every time.
		long first = random.nextLong();
		List<BakedQuad> all = new ArrayList<>(this.originalModel.getQuads(state, null, again(first), data, type));
		for (Direction each : Direction.values()) {
			all.addAll(this.originalModel.getQuads(state, each, again(first), data, type));
		}
		if (this.shell) {
			// None of these can be left out for a solid block next to it, since they are seen from inside too.
			return side == null ? this.thick.computeIfAbsent(all, this::thicken) : List.of();
		}
		List<BakedQuad> result = new ArrayList<>();
		for (BakedQuad quad : this.originalModel.getQuads(state, side, again(first), data, type)) {
			// A sheet is drawn again below, a panel keeps its faces.
			if (this.thickness == 0 || partner(quad, all) == null) {
				result.add(quad);
			}
		}
		if (side == null) {
			result.addAll(this.thick.computeIfAbsent(all, this::thicken));
		}
		return result;
	}

	/** What the sheets or panels among these faces get. */
	private List<BakedQuad> thicken(List<BakedQuad> all) {
		List<BakedQuad> result = new ArrayList<>();
		if (this.shell) {
			all.forEach(quad -> result.addAll(this.build(quad)));
			return List.copyOf(Crossings.apart(List.of(), result));
		}
		List<BakedQuad> solid = all.stream().filter(quad -> partner(quad, all) == null).toList();
		for (BakedQuad quad : all) {
			if (isFirst(quad) && partner(quad, all) != null) {
				for (BakedQuad part : this.build(quad)) {
					if (!isCovered(part, solid)) {
						result.add(part);
					}
				}
			}
		}
		return List.copyOf(Crossings.apart(this.thickness == 0 ? all : solid, result));
	}

	/** Dice that fall the same way once more. Models that come in several turns pick one with the first throw. */
	private static RandomSource again(long first) {
		return new LegacyRandomSource(first) {
			private boolean thrown;

			@Override
			public long nextLong() {
				if (this.thrown) {
					return super.nextLong();
				}
				this.thrown = true;
				return first;
			}
		};
	}

	/**
	 * Whether the solid parts of the model already show all of this face, as the frame of scaffolding does for the sides of
	 * its lid. Two faces in one spot flicker.
	 */
	private static boolean isCovered(BakedQuad part, List<BakedQuad> solid) {
		if (solid.isEmpty()) {
			return false;
		}
		Vec3 normal = normal(part);
		Vec3 start = corner(part, 0);
		Vec3 one = corner(part, 1).subtract(start);
		Vec3 three = corner(part, 3).subtract(start);
		// A spot in the middle of every pixel the face could span, since several faces may cover it between them.
		for (int i = 0; i < 16; i++) {
			for (int j = 0; j < 16; j++) {
				Vec3 spot = start.add(one.scale((i + 0.5) / 16)).add(three.scale((j + 0.5) / 16));
				if (solid.stream().noneMatch(face -> shows(face, spot, normal))) {
					return false;
				}
			}
		}
		return true;
	}

	/** Whether a face looks the given way and has this spot on it. */
	private static boolean shows(BakedQuad face, Vec3 spot, Vec3 normal) {
		Vec3 start = corner(face, 0);
		Vec3 away = spot.subtract(start);
		if (Math.abs(away.dot(normal)) > NEAR || normal(face).dot(normal) < 1 - NEAR) {
			return false;
		}
		for (Vec3 edge : new Vec3[] {corner(face, 1).subtract(start), corner(face, 3).subtract(start)}) {
			double along = away.dot(edge) / edge.lengthSqr();
			if (along < -NEAR || along > 1 + NEAR) {
				return false;
			}
		}
		return true;
	}

	/** Which of two faces that look opposite ways stands for both. */
	private static boolean isFirst(BakedQuad quad) {
		Vec3 normal = normal(quad);
		return normal.x + normal.y * 0.9 + normal.z * 0.8 > 0;
	}

	/** The face on the other side of a sheet or panel, or null when this face is not part of one. */
	@Nullable
	private BakedQuad partner(BakedQuad quad, List<BakedQuad> all) {
		Vec3 normal = normal(quad);
		double behind = this.thickness == 0 ? PANEL : 0;
		for (BakedQuad other : all) {
			if (other != quad && other.getSprite() == quad.getSprite() && normal(other).dot(normal) < -1 + NEAR
				&& Math.abs(corner(quad, 0).subtract(corner(other, 0)).dot(normal) - behind) < NEAR && isBehind(quad, other, normal)) {
				return other;
			}
		}
		return null;
	}

	/** Whether the corners of one face are straight behind the corners of the other. */
	private static boolean isBehind(BakedQuad quad, BakedQuad other, Vec3 normal) {
		for (int i = 0; i < 4; i++) {
			Vec3 spot = corner(quad, i);
			boolean found = false;
			for (int j = 0; j < 4; j++) {
				Vec3 away = corner(other, j).subtract(spot);
				found |= away.subtract(normal.scale(away.dot(normal))).lengthSqr() < NEAR * NEAR;
			}
			if (!found) {
				return false;
			}
		}
		return true;
	}

	static Vec3 corner(BakedQuad quad, int index) {
		int[] vertices = quad.getVertices();
		return new Vec3(at(vertices, index, 0), at(vertices, index, 1), at(vertices, index, 2));
	}

	static Vec3 normal(BakedQuad quad) {
		Vec3 normal = corner(quad, 1).subtract(corner(quad, 0)).cross(corner(quad, 2).subtract(corner(quad, 0))).normalize();
		return normal.dot(Vec3.atLowerCornerOf(quad.getDirection().getNormal())) < 0 ? normal.scale(-1) : normal;
	}

	/** The front, back and sides that a face turns into. */
	private List<BakedQuad> build(BakedQuad quad) {
		Vec3 normal = normal(quad);
		Vec3 front = Vec3.ZERO;
		Vec3 back = normal.scale(-PANEL);
		List<BakedQuad> result = new ArrayList<>();
		if (this.thickness > 0) {
			front = normal.scale(this.thickness / 2);
			back = normal.scale(-this.thickness / 2);
			Direction.Axis axis = quad.getDirection().getAxis();
			double facing = axis.choose(normal.x, normal.y, normal.z);
			if (Math.abs(facing) > 1 - NEAR) {
				// A sheet lying against the side of its block stays inside it, and a pixel thick one on the edge between two
				// pixels, like the second floor of scaffolding, goes behind that edge instead of straddling it.
				double at = axis.choose(corner(quad, 0).x, corner(quad, 0).y, corner(quad, 0).z);
				boolean onEdge = this.thickness == 1.0 / 16 && Math.abs(at * 16 - Math.round(at * 16)) < NEAR;
				double low = at <= 1.0 / 16 + NEAR ? 0 : at >= 15.0 / 16 - NEAR ? 1 - this.thickness
					: at - (!onEdge ? this.thickness / 2 : facing > 0 ? this.thickness : 0);
				double high = low + this.thickness;
				front = normal.scale(((facing > 0 ? high : low) - at) * facing);
				back = normal.scale(((facing > 0 ? low : high) - at) * facing);
			}
			result.add(face(quad, front, false));
			result.add(face(quad, back, true));
		}
		sides(quad, front, back, result);
		return result;
	}

	static BakedQuad moved(BakedQuad quad, Vec3 move) {
		return face(quad, move, false);
	}

	/** The face moved over, and turned around for the far side of a sheet. */
	private static BakedQuad face(BakedQuad quad, Vec3 move, boolean turned) {
		int[] from = quad.getVertices();
		int[] vertices = from.clone();
		for (int i = 0; i < 4; i++) {
			int source = turned ? (4 - i) % 4 : i;
			System.arraycopy(from, source * CORNER, vertices, i * CORNER, CORNER);
			Vec3 spot = corner(quad, source).add(move);
			place(vertices, i, spot);
			vertices[i * CORNER + NORMAL] = 0;
		}
		Direction direction = turned ? quad.getDirection().getOpposite() : quad.getDirection();
		return new BakedQuad(vertices, quad.getTintIndex(), direction, quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion());
	}

	/** A wall wherever a painted texel borders an empty one, from the back to the front, a pixel of depth at a time. */
	private void sides(BakedQuad quad, Vec3 front, Vec3 back, List<BakedQuad> result) {
		TextureAtlasSprite sprite = quad.getSprite();
		int width = sprite.contents().width();
		int height = sprite.contents().height();
		// Where each corner is on the texture, in texels.
		double[][] texels = new double[4][];
		for (int i = 0; i < 4; i++) {
			texels[i] = new double[] {
				whole((at(quad.getVertices(), i, 4) - sprite.getU0()) / (sprite.getU1() - sprite.getU0()) * width),
				whole((at(quad.getVertices(), i, 5) - sprite.getV0()) / (sprite.getV1() - sprite.getV0()) * height)
			};
		}
		double[] low = {width, height};
		double[] high = {0, 0};
		for (double[] texel : texels) {
			for (int axis = 0; axis < 2; axis++) {
				low[axis] = Math.min(low[axis], texel[axis]);
				high[axis] = Math.max(high[axis], texel[axis]);
			}
		}
		int[] first = {(int) Math.floor(low[0] + 0.01), (int) Math.floor(low[1] + 0.01)};
		int[] end = {(int) Math.ceil(high[0] - 0.01), (int) Math.ceil(high[1] - 0.01)};
		boolean[][] painted = new boolean[width][height];
		for (int u = Math.max(0, first[0]); u < Math.min(width, end[0]); u++) {
			for (int v = Math.max(0, first[1]); v < Math.min(height, end[1]); v++) {
				painted[u][v] = !sprite.contents().isTransparent(0, u, v);
			}
		}
		int slices = Math.max(1, (int) Math.round(front.distanceTo(back) * 16));
		for (int across = 0; across < 2; across++) {
			int along = 1 - across;
			for (int step = -1; step <= 1; step += 2) {
				// The walls of a shell meet at the corners of the block, where two of them in one spot would flicker.
				int margin = this.shell ? 1 : 0;
				for (int line = first[across] + margin; line < end[across] - margin; line++) {
					int start = -1;
					for (int k = first[along]; k <= end[along]; k++) {
						boolean edge = false;
						if (k < end[along] && isPainted(painted, across, line, k)) {
							boolean outside = line + step < first[across] || line + step >= end[across];
							// A panel has its own faces around the edge, and in a shell the next face covers it.
							edge = outside ? this.thickness > 0 && !this.shell : !isPainted(painted, across, line + step, k);
						}
						if (edge && start < 0) {
							start = k;
						} else if (!edge && start >= 0) {
							wall(quad, texels, across, step, line, start, k, low, high, front, back, slices, result);
							start = -1;
						}
					}
				}
			}
		}
	}

	/** The game pulls textures in by a hair, so that nothing of the next one shows. The walls belong where the texels are. */
	private static double whole(double texel) {
		return Math.abs(texel - Math.round(texel)) < PULLED ? Math.round(texel) : texel;
	}

	private static boolean isPainted(boolean[][] painted, int across, int line, int k) {
		int u = across == 0 ? line : k;
		int v = across == 0 ? k : line;
		return u >= 0 && v >= 0 && u < painted.length && v < painted[0].length && painted[u][v];
	}

	/** The wall along one side of a run of texels. */
	private static void wall(
		BakedQuad quad, double[][] texels, int across, int step, int line, int start, int end, double[] low, double[] high,
		Vec3 front, Vec3 back, int slices, List<BakedQuad> result
	) {
		int along = 1 - across;
		TextureAtlasSprite sprite = quad.getSprite();
		double edge = Math.clamp(step > 0 ? line + 1 : line, low[across], high[across]);
		double from = Math.clamp(start, low[along], high[along]);
		double to = Math.clamp(end, low[along], high[along]);
		Vec3 here = spot(quad, texels, across, edge, from);
		Vec3 there = spot(quad, texels, across, edge, to);
		Vec3 outward = spot(quad, texels, across, edge + step, from).subtract(here).normalize();
		// Every slice of depth shows the texel that the wall belongs to, as wide as the slice is deep. Tiny players see a
		// fine grain in every texel, which would be pulled long if the wall showed less of it.
		double texel = Math.max(line, low[across]);
		double depth = Math.min(front.distanceTo(back) * 16 / slices, Math.min(line + 1, high[across]) - texel);
		for (int slice = 0; slice < slices; slice++) {
			Vec3 near = back.lerp(front, (double) slice / slices);
			Vec3 far = back.lerp(front, (slice + 1.0) / slices);
			Vec3[] spots = {here.add(near), there.add(near), there.add(far), here.add(far)};
			double[] runs = {from, to, to, from};
			double[] colours = {texel, texel, texel + depth, texel + depth};
			boolean flip = spots[1].subtract(spots[0]).cross(spots[2].subtract(spots[0])).dot(outward) < 0;
			int[] vertices = quad.getVertices().clone();
			for (int i = 0; i < 4; i++) {
				int source = flip ? (4 - i) % 4 : i;
				place(vertices, i, spots[source]);
				double u = across == 0 ? colours[source] : runs[source];
				double v = across == 0 ? runs[source] : colours[source];
				vertices[i * CORNER + 4] = Float.floatToRawIntBits(sprite.getU((float) (u / sprite.contents().width())));
				vertices[i * CORNER + 5] = Float.floatToRawIntBits(sprite.getV((float) (v / sprite.contents().height())));
				vertices[i * CORNER + NORMAL] = 0;
			}
			Direction direction = Direction.getNearest(outward.x, outward.y, outward.z);
			result.add(new BakedQuad(vertices, quad.getTintIndex(), direction, sprite, quad.isShade(), quad.hasAmbientOcclusion()));
		}
	}

	/** Where on the face a spot of the texture is drawn. */
	private static Vec3 spot(BakedQuad quad, double[][] texels, int across, double acrossAt, double alongAt) {
		double u = across == 0 ? acrossAt : alongAt;
		double v = across == 0 ? alongAt : acrossAt;
		double oneU = texels[1][0] - texels[0][0];
		double oneV = texels[1][1] - texels[0][1];
		double threeU = texels[3][0] - texels[0][0];
		double threeV = texels[3][1] - texels[0][1];
		double whole = oneU * threeV - oneV * threeU;
		double one = ((u - texels[0][0]) * threeV - (v - texels[0][1]) * threeU) / whole;
		double three = (oneU * (v - texels[0][1]) - oneV * (u - texels[0][0])) / whole;
		Vec3 start = corner(quad, 0);
		return start.add(corner(quad, 1).subtract(start).scale(one)).add(corner(quad, 3).subtract(start).scale(three));
	}

	private static void place(int[] vertices, int corner, Vec3 spot) {
		vertices[corner * CORNER] = Float.floatToRawIntBits((float) spot.x);
		vertices[corner * CORNER + 1] = Float.floatToRawIntBits((float) spot.y);
		vertices[corner * CORNER + 2] = Float.floatToRawIntBits((float) spot.z);
	}

	private static float at(int[] vertices, int corner, int offset) {
		return Float.intBitsToFloat(vertices[corner * CORNER + offset]);
	}
}
