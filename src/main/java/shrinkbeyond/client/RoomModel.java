package shrinkbeyond.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.interact.Hideouts;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.pixel.PixelGrid;

/**
 * A hollow block: its normal model with real holes where the openings are, and walls on the inside. Without a place
 * in the world, like in an enderman's hands, it is just the normal model. Works best when the model's faces line up
 * with whole pixels.
 */
public class RoomModel extends BakedModelWrapper<BakedModel> {
	/** Position, colour, texture, light and normal of one corner. */
	private static final int CORNER = 8;
	private static final ModelProperty<Room> ROOM = new ModelProperty<>();
	/** What each block was before it got hollowed out. */
	private static final Map<BlockState, PixelGrid> ORIGINALS = new ConcurrentHashMap<>();

	private final BakedModel outer = new Outer(this);
	private final BakedModel inner = new Inner(this);

	private record Room(PixelGrid holes, PixelGrid original, Map<RenderType, List<BakedQuad>> walls) {
		/** Whether this pixel was taken out of the block. */
		boolean isOpen(int x, int y, int z) {
			return this.original.isFilled(x, y, z) && !this.holes.isFilled(x, y, z);
		}
	}

	public RoomModel(BakedModel original) {
		super(original);
	}

	/** The normal model with the openings taken out. */
	public BakedModel outer() {
		return this.outer;
	}

	/** Only the walls on the inside. */
	public BakedModel inner() {
		return this.inner;
	}

	@Override
	public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
		ModelData own = super.getModelData(level, pos, state, data);
		// A barrel or crafter is only drawn hollow when it has holes or is open, and then they are its own.
		boolean container = Hideouts.isHidingPlace(state);
		boolean changed = !own.has(ROOM) && Shells.isChanged(level, pos, state);
		PixelGrid holes = own.has(ROOM) || container && !changed ? null
			: container ? Shells.pixels(level, pos, state) : changed ? lined(state, Shells.pixels(level, pos, state)) : TinyShapes.pixels(state);
		if (holes == null) {
			return own;
		}
		PixelGrid original = ORIGINALS.computeIfAbsent(state, key -> PixelGrid.of(key, TinyShapes.normal(key)));
		ShellLight light = container ? ShellLight.of(level, pos, holes) : RoomLight.on(level, pos, state);
		Map<RenderType, List<BakedQuad>> walls = PixelModel.insideOf(level, pos.immutable(), holes, original, light);
		return own.derive().with(ROOM, new Room(holes, original, walls)).build();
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

	@Override
	public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
		ChunkRenderTypeSet own = super.getRenderTypes(state, random, data);
		Room room = data.get(ROOM);
		return room == null ? own : ChunkRenderTypeSet.union(own, ChunkRenderTypeSet.of(room.walls().keySet()));
	}

	@Override
	public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data, @Nullable RenderType type) {
		List<BakedQuad> quads = this.holed(state, side, random, data, type);
		if (side != null || !data.has(ROOM)) {
			return quads;
		}
		List<BakedQuad> both = new ArrayList<>(quads);
		both.addAll(this.walls(data, type));
		return both;
	}

	private List<BakedQuad> holed(BlockState state, Direction side, RandomSource random, ModelData data, RenderType type) {
		Room room = data.get(ROOM);
		if (room == null) {
			return this.originalModel.getQuads(state, side, random, data, type);
		}
		// Walls may be drawn in a layer the block itself does not use.
		if (type != null && state != null && !this.originalModel.getRenderTypes(state, RandomSource.create(0), data).contains(type)) {
			return List.of();
		}
		List<BakedQuad> quads = new ArrayList<>();
		for (BakedQuad quad : this.originalModel.getQuads(state, side, random, data, type)) {
			cut(quad, room::isOpen, false, quads);
		}
		return quads;
	}

	private List<BakedQuad> walls(ModelData data, RenderType type) {
		Room room = data.get(ROOM);
		if (room == null) {
			return List.of();
		}
		if (type != null) {
			return room.walls().getOrDefault(type, List.of());
		}
		return room.walls().values().stream().flatMap(List::stream).toList();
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
		Direction side = quad.getDirection();
		int normal = side.getAxis().ordinal();
		int a = normal == 0 ? 2 : 0;
		int b = normal == 1 ? 2 : 1;
		boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
		int[] vertices = quad.getVertices();

		// The layer of pixels right behind the face.
		float plane = at(vertices, 0, normal);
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
			if (!isNear(at(vertices, corner, normal), plane)) {
				result.add(quad);
				return;
			}
			minA = Math.min(minA, at(vertices, corner, a));
			maxA = Math.max(maxA, at(vertices, corner, a));
			minB = Math.min(minB, at(vertices, corner, b));
			maxB = Math.max(maxB, at(vertices, corner, b));
		}
		// Which corner of the rectangle each vertex is, and the other way around.
		int[][] vertexAt = {{-1, -1}, {-1, -1}};
		for (int corner = 0; corner < 4; corner++) {
			float ca = at(vertices, corner, a);
			float cb = at(vertices, corner, b);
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
					quad, a, b, vertexAt, minA, maxA, minB, maxB,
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
		BakedQuad quad, int a, int b, int[][] vertexAt, float minA, float maxA, float minB, float maxB,
		float lowA, float highA, float lowB, float highB
	) {
		int[] from = quad.getVertices();
		int[] vertices = from.clone();
		for (int corner = 0; corner < 4; corner++) {
			float ca = isNear(at(from, corner, a), minA) ? lowA : highA;
			float cb = isNear(at(from, corner, b), minB) ? lowB : highB;
			vertices[corner * CORNER + a] = Float.floatToRawIntBits(ca);
			vertices[corner * CORNER + b] = Float.floatToRawIntBits(cb);
			float t = (ca - minA) / (maxA - minA);
			float s = (cb - minB) / (maxB - minB);
			for (int texture = 4; texture <= 5; texture++) {
				float low = lerp(t, at(from, vertexAt[0][0], texture), at(from, vertexAt[1][0], texture));
				float high = lerp(t, at(from, vertexAt[0][1], texture), at(from, vertexAt[1][1], texture));
				vertices[corner * CORNER + texture] = Float.floatToRawIntBits(lerp(s, low, high));
			}
		}
		return new BakedQuad(vertices, quad.getTintIndex(), quad.getDirection(), quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion());
	}

	private static float at(int[] vertices, int corner, int offset) {
		return Float.intBitsToFloat(vertices[corner * CORNER + offset]);
	}

	private static float lerp(float part, float from, float to) {
		return from + (to - from) * part;
	}

	private static boolean isNear(float a, float b) {
		return Math.abs(a - b) < 0.001F;
	}

	private static final class Outer extends BakedModelWrapper<RoomModel> {
		Outer(RoomModel room) {
			super(room);
		}

		@Override
		public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data, @Nullable RenderType type) {
			return this.originalModel.holed(state, side, random, data, type);
		}
	}

	private static final class Inner extends BakedModelWrapper<RoomModel> {
		Inner(RoomModel room) {
			super(room);
		}

		@Override
		public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data, @Nullable RenderType type) {
			return side == null ? this.originalModel.walls(data, type) : List.of();
		}

		@Override
		public boolean useAmbientOcclusion(BlockState state, RenderType type) {
			return false;
		}
	}
}
