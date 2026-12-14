package shrinkbeyond.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.interact.Fixtures;
import shrinkbeyond.interact.Holes;
import shrinkbeyond.pixel.PixelGrid;

/**
 * The normal model of a lever, door, rail or the like, with the holes that were dug into it. Faces are cut texel by
 * texel, so this also works for slopes. The handle of a lever leans, so once it has been dug into it is drawn pixel by
 * pixel, the way it is aimed at.
 */
public class FixtureModel extends BakedModelWrapper<BakedModel> {
	/** Position, colour, texture, light and normal of one corner. */
	private static final int CORNER = 8;
	private static final ModelProperty<Cut> CUT = new ModelProperty<>();
	private static final Set<String> CONTENTS = Set.of(
		"block/water_still", "block/lava_still", "block/powder_snow", "block/campfire_fire", "block/soul_campfire_fire"
	);
	private static final Set<String> POT = Set.of("block/flower_pot", "block/dirt");
	/** The corners of each side of a cube, in the order the game draws them: down, up, north, south, west, east. */
	private static final int[][][] CORNERS = {
		{{0, 0, 1}, {0, 0, 0}, {1, 0, 0}, {1, 0, 1}},
		{{0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}},
		{{1, 1, 0}, {1, 0, 0}, {0, 0, 0}, {0, 1, 0}},
		{{0, 1, 1}, {0, 0, 1}, {1, 0, 1}, {1, 1, 1}},
		{{0, 1, 0}, {0, 0, 0}, {0, 0, 1}, {0, 1, 1}},
		{{1, 1, 1}, {1, 0, 1}, {1, 0, 0}, {1, 1, 0}}
	};

	/**
	 * What the block was, what is left of it, and what shows where it was cut.
	 *
	 * @param crossing whether parts of the model run through each other, with faces that nobody sees until one is gone
	 * @param stick what is left of a lever handle that was dug into, or null
	 */
	private record Cut(PixelGrid whole, PixelGrid left, Map<RenderType, List<BakedQuad>> walls, boolean crossing, @Nullable List<Peg> stick) {
	}

	/** One pixel of a lever handle, and where its colour is on the texture. */
	private record Peg(int index, int column, int row) {
	}

	public FixtureModel(BakedModel original) {
		super(original);
	}

	@Override
	public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
		ModelData own = super.getModelData(level, pos, state, data);
		// Chunks are drawn from copies of the world, which know nothing about holes.
		if (own.has(CUT) || Minecraft.getInstance().level == null || Holes.at(Minecraft.getInstance().level, pos, state) == null) {
			return own;
		}
		PixelGrid whole = Fixtures.whole(state);
		PixelGrid left = Fixtures.pixels(Minecraft.getInstance().level, pos, state);
		List<Peg> stick = new ArrayList<>();
		boolean dugStick = false;
		PixelGrid.Editor wholeRest = whole.edit();
		PixelGrid.Editor leftRest = left.edit();
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			int[] texel = whole.isFilled(i) ? Fixtures.onStick(state, i) : null;
			if (texel == null) {
				continue;
			}
			wholeRest.set(i, Blocks.AIR.defaultBlockState());
			leftRest.set(i, Blocks.AIR.defaultBlockState());
			if (left.isFilled(i)) {
				stick.add(new Peg(i, texel[0], texel[1]));
			} else {
				dugStick = true;
			}
		}
		Map<RenderType, List<BakedQuad>> walls = PixelModel.insideOf(
			level, pos.immutable(), leftRest.build(), wholeRest.build(),
			ShellLight.even(LightTexture.pack(level.getBrightness(LightLayer.BLOCK, pos), level.getBrightness(LightLayer.SKY, pos)))
		);
		return own.derive().with(CUT, new Cut(whole, left, walls, state.getBlock() instanceof CampfireBlock || state.getBlock() instanceof FlowerPotBlock, dugStick ? stick : null)).build();
	}

	@Override
	public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
		ChunkRenderTypeSet own = super.getRenderTypes(state, random, data);
		Cut cut = data.get(CUT);
		return cut == null ? own : ChunkRenderTypeSet.union(own, ChunkRenderTypeSet.of(cut.walls().keySet()));
	}

	@Override
	public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data, @Nullable RenderType type) {
		Cut cut = data.get(CUT);
		if (cut == null) {
			return super.getQuads(state, side, random, data, type);
		}
		List<BakedQuad> quads = new ArrayList<>();
		// Walls may be drawn in a layer the block itself does not use.
		if (type == null || state == null || this.originalModel.getRenderTypes(state, RandomSource.create(0), data).contains(type)) {
			TextureAtlasSprite stick = null;
			for (BakedQuad quad : this.originalModel.getQuads(state, side, random, data, type)) {
				String texture = quad.getSprite().contents().name().getPath();
				boolean plant = state != null && state.getBlock() instanceof FlowerPotBlock && !POT.contains(texture);
				if (CONTENTS.contains(texture) || plant) {
					// What is in a cauldron or pot has no pixels to lose, and neither has a fire.
					quads.add(quad);
				} else if (!texture.equals("block/lever")) {
					cut(quad, cut, quads);
				} else if (cut.stick() == null) {
					quads.add(quad);
				} else {
					stick = quad.getSprite();
				}
			}
			if (stick != null) {
				for (Peg peg : cut.stick()) {
					draw(peg, cut.left(), stick, quads);
				}
			}
		}
		if (side == null) {
			if (type != null) {
				quads.addAll(cut.walls().getOrDefault(type, List.of()));
			} else {
				cut.walls().values().forEach(quads::addAll);
			}
		}
		return quads;
	}

	private static void cut(BakedQuad quad, Cut cut, List<BakedQuad> result) {
		int[] vertices = quad.getVertices();
		Vec3[] corners = new Vec3[4];
		for (int i = 0; i < 4; i++) {
			corners[i] = new Vec3(at(vertices, i, 0), at(vertices, i, 1), at(vertices, i, 2));
		}
		Vec3 normal = corners[1].subtract(corners[0]).cross(corners[2].subtract(corners[0])).normalize();
		if (normal.dot(Vec3.atLowerCornerOf(quad.getDirection().getNormal())) < 0) {
			normal = normal.scale(-1);
		}
		int across = texels(quad.getSprite(), vertices, 0, 1);
		int up = texels(quad.getSprite(), vertices, 0, 3);

		boolean[] there = new boolean[across * up];
		boolean whole = true;
		for (int j = 0; j < up; j++) {
			for (int i = 0; i < across; i++) {
				Vec3 middle = between(corners, (i + 0.5) / across, (j + 0.5) / up);
				// The walls of the holes have a face there once it can be seen.
				boolean hidden = cut.crossing() && isPart(cut.whole(), middle.add(normal.scale(0.5 / 16)).scale(16));
				there[j * across + i] = !hidden && !isGone(cut, middle.subtract(normal.scale(0.5 / 16)).scale(16));
				whole &= there[j * across + i];
			}
		}
		if (whole) {
			result.add(quad);
			return;
		}

		// Joins what is left into rectangles.
		for (int j = 0; j < up; j++) {
			for (int i = 0; i < across; i++) {
				if (!there[j * across + i]) {
					continue;
				}
				int endI = i + 1;
				while (endI < across && there[j * across + endI]) {
					endI++;
				}
				int endJ = j + 1;
				while (endJ < up && isRow(there, endJ * across, i, endI)) {
					endJ++;
				}
				for (int y = j; y < endJ; y++) {
					for (int x = i; x < endI; x++) {
						there[y * across + x] = false;
					}
				}
				result.add(part(quad, (float) i / across, (float) endI / across, (float) j / up, (float) endJ / up));
			}
		}
	}

	/** How many texels of the texture lie between two corners. */
	private static int texels(TextureAtlasSprite sprite, int[] vertices, int from, int to) {
		float across = Math.abs(at(vertices, to, 4) - at(vertices, from, 4)) / (sprite.getU1() - sprite.getU0()) * sprite.contents().width();
		float down = Math.abs(at(vertices, to, 5) - at(vertices, from, 5)) / (sprite.getV1() - sprite.getV0()) * sprite.contents().height();
		return Math.clamp(Math.round(Math.max(across, down)), 1, 32);
	}

	private static boolean isPart(PixelGrid whole, Vec3 spot) {
		int x = (int) Math.floor(spot.x);
		int y = (int) Math.floor(spot.y);
		int z = (int) Math.floor(spot.z);
		return x >= 0 && x < 16 && y >= 0 && y < 16 && z >= 0 && z < 16 && whole.isFilled(x, y, z);
	}

	/** Whether the pixel that was closest to this spot, in pixels, has been dug out. */
	private static boolean isGone(Cut cut, Vec3 spot) {
		int nearest = -1;
		double distance = 1.05 * 1.05;
		for (int x = (int) Math.floor(spot.x) - 1; x <= Math.floor(spot.x) + 1; x++) {
			for (int y = (int) Math.floor(spot.y) - 1; y <= Math.floor(spot.y) + 1; y++) {
				for (int z = (int) Math.floor(spot.z) - 1; z <= Math.floor(spot.z) + 1; z++) {
					if (x < 0 || x > 15 || y < 0 || y > 15 || z < 0 || z > 15 || !cut.whole().isFilled(x, y, z)) {
						continue;
					}
					double away = spot.distanceToSqr(x + 0.5, y + 0.5, z + 0.5);
					if (away < distance) {
						distance = away;
						nearest = PixelGrid.index(x, y, z);
					}
				}
			}
		}
		return nearest >= 0 && !cut.left().isFilled(nearest);
	}

	private static boolean isRow(boolean[] there, int row, int from, int to) {
		for (int x = from; x < to; x++) {
			if (!there[row + x]) {
				return false;
			}
		}
		return true;
	}

	/** A spot on a face, going across from its first corner to its second and up to its fourth. */
	private static Vec3 between(Vec3[] corners, double across, double up) {
		return corners[0].lerp(corners[1], across).lerp(corners[3].lerp(corners[2], across), up);
	}

	/** The sides of a pixel that nothing covers, each in the one colour of that pixel. */
	private static void draw(Peg peg, PixelGrid left, TextureAtlasSprite sprite, List<BakedQuad> result) {
		int x = peg.index() & 15;
		int y = peg.index() >> 8;
		int z = peg.index() >> 4 & 15;
		float u = sprite.getU((peg.column() + 0.5F) / 16);
		float v = sprite.getV((peg.row() + 0.5F) / 16);
		for (Direction side : Direction.values()) {
			int nextX = x + side.getStepX();
			int nextY = y + side.getStepY();
			int nextZ = z + side.getStepZ();
			if (nextX >= 0 && nextX < 16 && nextY >= 0 && nextY < 16 && nextZ >= 0 && nextZ < 16 && left.isFilled(nextX, nextY, nextZ)) {
				continue;
			}
			int[] vertices = new int[4 * CORNER];
			for (int corner = 0; corner < 4; corner++) {
				int[] at = CORNERS[side.get3DDataValue()][corner];
				vertices[corner * CORNER] = Float.floatToRawIntBits((x + at[0]) / 16.0F);
				vertices[corner * CORNER + 1] = Float.floatToRawIntBits((y + at[1]) / 16.0F);
				vertices[corner * CORNER + 2] = Float.floatToRawIntBits((z + at[2]) / 16.0F);
				vertices[corner * CORNER + 3] = -1;
				vertices[corner * CORNER + 4] = Float.floatToRawIntBits(u);
				vertices[corner * CORNER + 5] = Float.floatToRawIntBits(v);
			}
			result.add(new BakedQuad(vertices, -1, side, sprite, true, false));
		}
	}

	/** A smaller piece of a face, with the same piece of its texture. */
	private static BakedQuad part(BakedQuad quad, float left, float right, float bottom, float top) {
		int[] from = quad.getVertices();
		int[] vertices = from.clone();
		for (int corner = 0; corner < 4; corner++) {
			float across = corner == 1 || corner == 2 ? right : left;
			float up = corner >= 2 ? top : bottom;
			// Position and texture, not the colour, light and normal in between.
			for (int value : new int[] {0, 1, 2, 4, 5}) {
				float low = lerp(across, at(from, 0, value), at(from, 1, value));
				float high = lerp(across, at(from, 3, value), at(from, 2, value));
				vertices[corner * CORNER + value] = Float.floatToRawIntBits(lerp(up, low, high));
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
}
