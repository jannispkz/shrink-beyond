package shrinkbeyond.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.interact.Fixtures;
import shrinkbeyond.interact.Holes;
import shrinkbeyond.pixel.PixelGrid;

/**
 * The normal model of a lever, door, rail or the like, with the holes that were dug into it. Faces are cut texel by
 * texel, so this also works for slopes. The handle of a lever leans, so once it has been dug into it is drawn pixel by
 * pixel, the way it is aimed at.
 */
public class FixtureModel extends ChangedModel {
	private static final Set<String> CONTENTS = Set.of(
		"block/water_still", "block/lava_still", "block/powder_snow", "block/campfire_fire", "block/soul_campfire_fire"
	);
	/** The position and the place on the texture, among the numbers of a corner. */
	private static final int[] PLACED = {0, 1, 2, Quads.U, Quads.V};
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
	 * What the block was and what is left of it.
	 *
	 * @param crossing whether parts of the model run through each other, with faces that nobody sees until one is gone
	 * @param stick what is left of a lever handle that was dug into, or null
	 */
	private record Cut(PixelGrid whole, PixelGrid left, boolean crossing, boolean pot, @Nullable List<Peg> stick) {
	}

	/** One pixel of a lever handle, and where its colour is on the texture. */
	private record Peg(int index, int column, int row) {
	}

	public FixtureModel(BlockStateModel original) {
		super(original);
	}

	@Override
	public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts) {
		// Chunks are drawn from copies of the world, which know nothing about holes.
		if (Minecraft.getInstance().level == null || Holes.at(Minecraft.getInstance().level, pos, state) == null) {
			super.collectParts(level, pos, state, random, parts);
			return;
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
		boolean pot = state.getBlock() instanceof FlowerPotBlock;
		Cut cut = new Cut(whole, left, state.getBlock() instanceof CampfireBlock || pot, pot, dugStick ? stick : null);
		for (BlockStateModelPart part : Models.parts(this.original, level, pos, state, random)) {
			parts.add(QuadPart.of(part, quads -> cut(quads, cut)));
		}
		List<BakedQuad> walls = PixelModel.insideOf(
			level, pos.immutable(), leftRest.build(), wholeRest.build(),
			ShellLight.even(LightCoordsUtil.pack(level.getBrightness(LightLayer.BLOCK, pos), level.getBrightness(LightLayer.SKY, pos)))
		);
		parts.add(QuadPart.inside(walls, this.particleMaterial(level, pos, state)));
	}

	private static List<BakedQuad> cut(List<BakedQuad> all, Cut cut) {
		List<BakedQuad> quads = new ArrayList<>();
		BakedQuad.MaterialInfo stick = null;
		for (BakedQuad quad : all) {
			String texture = Quads.sprite(quad).contents().name().getPath();
			boolean plant = cut.pot() && !POT.contains(texture);
			if (CONTENTS.contains(texture) || plant) {
				// What is in a cauldron or pot has no pixels to lose, and neither has a fire.
				quads.add(quad);
			} else if (!texture.equals("block/lever")) {
				// Where parts run through each other, the walls of the holes have a face once it can be seen.
				Vec3 ahead = Vec3.atLowerCornerOf(quad.direction().getUnitVec3i());
				cut(quad, spot -> cut.crossing() && isPart(cut.whole(), spot.add(ahead)) || isGone(cut, spot), quads);
			} else if (cut.stick() == null) {
				quads.add(quad);
			} else {
				stick = quad.materialInfo();
			}
		}
		if (stick != null) {
			for (Peg peg : cut.stick()) {
				draw(peg, cut.left(), stick, quads);
			}
		}
		return quads;
	}

	/** Takes the texels out of a face that have nothing behind them any more, asked by the spot in pixels right behind them. */
	static void cut(BakedQuad quad, Predicate<Vec3> gone, List<BakedQuad> result) {
		int[] corners = Quads.corners(quad);
		Vec3[] spots = new Vec3[4];
		for (int i = 0; i < 4; i++) {
			spots[i] = new Vec3(Quads.at(corners, i, 0), Quads.at(corners, i, 1), Quads.at(corners, i, 2));
		}
		Vec3 normal = spots[1].subtract(spots[0]).cross(spots[2].subtract(spots[0])).normalize();
		if (normal.dot(Vec3.atLowerCornerOf(quad.direction().getUnitVec3i())) < 0) {
			normal = normal.scale(-1);
		}
		int across = texels(Quads.sprite(quad), corners, 0, 1);
		int up = texels(Quads.sprite(quad), corners, 0, 3);

		boolean[] there = new boolean[across * up];
		boolean whole = true;
		for (int j = 0; j < up; j++) {
			for (int i = 0; i < across; i++) {
				Vec3 middle = between(spots, (i + 0.5) / across, (j + 0.5) / up);
				there[j * across + i] = !gone.test(middle.subtract(normal.scale(0.5 / 16)).scale(16));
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
				result.add(part(quad, corners, (float) i / across, (float) endI / across, (float) j / up, (float) endJ / up));
			}
		}
	}

	/** How many texels of the texture lie between two corners. */
	private static int texels(TextureAtlasSprite sprite, int[] corners, int from, int to) {
		float across = Math.abs(Quads.at(corners, to, Quads.U) - Quads.at(corners, from, Quads.U)) / (sprite.getU1() - sprite.getU0()) * sprite.contents().width();
		float down = Math.abs(Quads.at(corners, to, Quads.V) - Quads.at(corners, from, Quads.V)) / (sprite.getV1() - sprite.getV0()) * sprite.contents().height();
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
	private static void draw(Peg peg, PixelGrid left, BakedQuad.MaterialInfo material, List<BakedQuad> result) {
		int x = peg.index() & 15;
		int y = peg.index() >> 8;
		int z = peg.index() >> 4 & 15;
		TextureAtlasSprite sprite = material.sprite();
		float u = sprite.getU((peg.column() + 0.5F) / 16);
		float v = sprite.getV((peg.row() + 0.5F) / 16);
		for (Direction side : Direction.values()) {
			int nextX = x + side.getStepX();
			int nextY = y + side.getStepY();
			int nextZ = z + side.getStepZ();
			if (nextX >= 0 && nextX < 16 && nextY >= 0 && nextY < 16 && nextZ >= 0 && nextZ < 16 && left.isFilled(nextX, nextY, nextZ)) {
				continue;
			}
			int[] corners = new int[4 * Quads.CORNER];
			for (int corner = 0; corner < 4; corner++) {
				int[] at = CORNERS[side.get3DDataValue()][corner];
				Quads.set(corners, corner, 0, (x + at[0]) / 16.0F);
				Quads.set(corners, corner, 1, (y + at[1]) / 16.0F);
				Quads.set(corners, corner, 2, (z + at[2]) / 16.0F);
				Quads.set(corners, corner, Quads.U, u);
				Quads.set(corners, corner, Quads.V, v);
				corners[corner * Quads.CORNER + Quads.COLOR] = -1;
			}
			result.add(Quads.of(corners, side, material));
		}
	}

	/** A smaller piece of a face, with the same piece of its texture. */
	private static BakedQuad part(BakedQuad quad, int[] from, float left, float right, float bottom, float top) {
		int[] corners = from.clone();
		for (int corner = 0; corner < 4; corner++) {
			float across = corner == 1 || corner == 2 ? right : left;
			float up = corner >= 2 ? top : bottom;
			for (int value : PLACED) {
				float low = lerp(across, Quads.at(from, 0, value), Quads.at(from, 1, value));
				float high = lerp(across, Quads.at(from, 3, value), Quads.at(from, 2, value));
				Quads.set(corners, corner, value, lerp(up, low, high));
			}
		}
		return Quads.like(quad, corners, quad.direction());
	}

	private static float lerp(float part, float from, float to) {
		return from + (to - from) * part;
	}
}
