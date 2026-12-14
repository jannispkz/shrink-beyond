package shrinkbeyond.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import shrinkbeyond.interact.Hideouts;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.pixel.PixelGrid;

/**
 * A hollow block: its normal model with real holes where the openings are, and walls on the inside. Without a place
 * in the world, like in an enderman's hands, it is just the normal model. Works best when the model's faces line up
 * with whole pixels.
 */
public class RoomModel extends ChangedModel {
	/** What each block was before it got hollowed out. */
	private static final Map<BlockState, PixelGrid> ORIGINALS = new ConcurrentHashMap<>();

	public RoomModel(BlockStateModel original) {
		super(original);
	}

	@Override
	public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts) {
		// A barrel or crafter is only drawn hollow when it has holes or is open, and then they are its own.
		boolean container = Hideouts.isHidingPlace(state);
		boolean changed = Shells.isChanged(level, pos, state);
		PixelGrid left = container && !changed ? null
			: container ? Shells.pixels(level, pos, state) : changed ? lined(state, Shells.pixels(level, pos, state)) : TinyShapes.pixels(state);
		if (left == null) {
			super.collectParts(level, pos, state, random, parts);
			return;
		}
		PixelGrid whole = ORIGINALS.computeIfAbsent(state, key -> PixelGrid.of(key, TinyShapes.normal(key)));
		Holes holes = (x, y, z) -> whole.isFilled(x, y, z) && !left.isFilled(x, y, z);
		for (BlockStateModelPart part : Models.parts(this.original, level, pos, state, random)) {
			parts.add(QuadPart.of(part, quads -> {
				List<BakedQuad> cut = new ArrayList<>();
				quads.forEach(quad -> cut(quad, holes, false, cut));
				return cut;
			}));
		}
		ShellLight light = container ? ShellLight.of(level, pos, left) : RoomLight.on(level, pos, state);
		parts.add(QuadPart.inside(PixelModel.insideOf(level, pos.immutable(), left, whole, light), this.particleMaterial(level, pos, state)));
	}

	/** The same pixels, with the ones on the inside looking as dim as they do in a whole one. */
	private static PixelGrid lined(BlockState state, PixelGrid pixels) {
		BlockState lining = TinyShapes.lining(state);
		PixelGrid.Editor editor = pixels.edit();
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			if (pixels.get(i) == lining) {
				editor.set(i, state);
			}
		}
		return editor.build();
	}

	/** The pixels that are not there. */
	interface Holes {
		boolean isOpen(int x, int y, int z);
	}

	/**
	 * Takes the openings out of a face of the model. Faces that touch no opening stay as they are.
	 *
	 * @param within whether to do that with a face in the middle of a pixel too, which goes with that pixel
	 */
	static void cut(BakedQuad quad, Holes holes, boolean within, List<BakedQuad> result) {
		Direction side = quad.direction();
		int normal = side.getAxis().ordinal();
		int a = normal == 0 ? 2 : 0;
		int b = normal == 1 ? 2 : 1;
		boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
		int[] corners = Quads.corners(quad);

		// The layer of pixels right behind the face.
		float plane = Quads.at(corners, 0, normal);
		boolean between = Math.abs(plane * 16 - Math.round(plane * 16)) <= 0.02F;
		int behind = between ? Math.round(plane * 16) - (positive ? 1 : 0) : (int) Math.floor(plane * 16);
		if (!between && !within || behind < 0 || behind > 15) {
			result.add(quad);
			return;
		}

		float minA = 1.0F;
		float maxA = 0.0F;
		float minB = 1.0F;
		float maxB = 0.0F;
		for (int corner = 0; corner < 4; corner++) {
			if (!isNear(Quads.at(corners, corner, normal), plane)) {
				result.add(quad);
				return;
			}
			minA = Math.min(minA, Quads.at(corners, corner, a));
			maxA = Math.max(maxA, Quads.at(corners, corner, a));
			minB = Math.min(minB, Quads.at(corners, corner, b));
			maxB = Math.max(maxB, Quads.at(corners, corner, b));
		}
		// Which corner of the rectangle each vertex is, and the other way around.
		int[][] vertexAt = {{-1, -1}, {-1, -1}};
		for (int corner = 0; corner < 4; corner++) {
			float ca = Quads.at(corners, corner, a);
			float cb = Quads.at(corners, corner, b);
			if (!isNear(ca, minA) && !isNear(ca, maxA) || !isNear(cb, minB) && !isNear(cb, maxB)) {
				result.add(quad);
				return;
			}
			vertexAt[isNear(ca, minA) ? 0 : 1][isNear(cb, minB) ? 0 : 1] = corner;
		}
		if (vertexAt[0][0] < 0 || vertexAt[0][1] < 0 || vertexAt[1][0] < 0 || vertexAt[1][1] < 0) {
			result.add(quad);
			return;
		}

		int fromA = Math.max(0, (int) Math.floor(minA * 16 + 0.01F));
		int toA = Math.min(16, (int) Math.ceil(maxA * 16 - 0.01F));
		int fromB = Math.max(0, (int) Math.floor(minB * 16 + 0.01F));
		int toB = Math.min(16, (int) Math.ceil(maxB * 16 - 0.01F));
		boolean[] solid = new boolean[256];
		int[] pixel = new int[3];
		pixel[normal] = behind;
		boolean whole = true;
		for (int pb = fromB; pb < toB; pb++) {
			for (int pa = fromA; pa < toA; pa++) {
				pixel[a] = pa;
				pixel[b] = pb;
				solid[pb * 16 + pa] = !holes.isOpen(pixel[0], pixel[1], pixel[2]);
				whole &= solid[pb * 16 + pa];
			}
		}
		if (whole) {
			result.add(quad);
			return;
		}

		// Joins what is left into rectangles.
		for (int pb = fromB; pb < toB; pb++) {
			for (int pa = fromA; pa < toA; pa++) {
				if (!solid[pb * 16 + pa]) {
					continue;
				}
				int endA = pa + 1;
				while (endA < toA && solid[pb * 16 + endA]) {
					endA++;
				}
				int endB = pb + 1;
				while (endB < toB && isRow(solid, endB, pa, endA)) {
					endB++;
				}
				for (int y = pb; y < endB; y++) {
					for (int x = pa; x < endA; x++) {
						solid[y * 16 + x] = false;
					}
				}
				result.add(part(
					quad, corners, a, b, vertexAt, minA, maxA, minB, maxB,
					Math.max(minA, pa / 16.0F), Math.min(maxA, endA / 16.0F), Math.max(minB, pb / 16.0F), Math.min(maxB, endB / 16.0F)
				));
			}
		}
	}

	private static boolean isRow(boolean[] solid, int row, int from, int to) {
		for (int x = from; x < to; x++) {
			if (!solid[row * 16 + x]) {
				return false;
			}
		}
		return true;
	}

	/** A smaller piece of a face, with the same piece of its texture. */
	private static BakedQuad part(
		BakedQuad quad, int[] from, int a, int b, int[][] vertexAt, float minA, float maxA, float minB, float maxB,
		float lowA, float highA, float lowB, float highB
	) {
		int[] corners = from.clone();
		for (int corner = 0; corner < 4; corner++) {
			float ca = isNear(Quads.at(from, corner, a), minA) ? lowA : highA;
			float cb = isNear(Quads.at(from, corner, b), minB) ? lowB : highB;
			Quads.set(corners, corner, a, ca);
			Quads.set(corners, corner, b, cb);
			float t = (ca - minA) / (maxA - minA);
			float s = (cb - minB) / (maxB - minB);
			for (int texture = Quads.U; texture <= Quads.V; texture++) {
				float low = lerp(t, Quads.at(from, vertexAt[0][0], texture), Quads.at(from, vertexAt[1][0], texture));
				float high = lerp(t, Quads.at(from, vertexAt[0][1], texture), Quads.at(from, vertexAt[1][1], texture));
				Quads.set(corners, corner, texture, lerp(s, low, high));
			}
		}
		return Quads.like(quad, corners, quad.direction());
	}

	private static float lerp(float part, float from, float to) {
		return from + (to - from) * part;
	}

	private static boolean isNear(float a, float b) {
		return Math.abs(a - b) < 0.001F;
	}
}
