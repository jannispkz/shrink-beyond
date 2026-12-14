package shrinkbeyond.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.state.BlockState;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.pixel.PixelGrid;

/**
 * Standing and wall signs, drawn as the very pixels tiny players bump into and dig, with the picture of the sign's own
 * wood on them. Hanging signs fill whole pixels already, so those only get their holes.
 */
final class SignModel extends ChangedModel {
	/** The size of the picture a sign is painted with. */
	private static final float PICTURE = 32.0F;
	/** Each pixel of the board shows this much of the picture, both ways. */
	private static final float TEXEL = 1.5F;

	SignModel(BlockStateModel original) {
		super(original);
	}

	@Override
	public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts) {
		if (state.getBlock() instanceof StandingSignBlock || state.getBlock() instanceof WallSignBlock) {
			List<BakedQuad> wood = Models.all(Models.parts(this.original, random));
			if (!wood.isEmpty()) {
				List<BakedQuad> quads = draw(state, Shells.pixels(level, pos, state), wood.getFirst().materialInfo());
				parts.add(new QuadPart(
					List.of(List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), quads), this.particleMaterial(level, pos, state), false, false
				));
			}
			return;
		}
		if (!Shells.isChanged(level, pos, state)) {
			super.collectParts(level, pos, state, random, parts);
			return;
		}
		ShellCut.Left left = ShellCut.board(state, Shells.dug(level.getBlockEntity(pos)));
		for (BlockStateModelPart part : Models.parts(this.original, level, pos, state, random)) {
			parts.add(QuadPart.of(part, quads -> {
				List<BakedQuad> cut = new ArrayList<>();
				quads.forEach(quad -> FixtureModel.cut(quad, spot -> !left.at((float) spot.x, (float) spot.y, (float) spot.z), cut));
				return cut;
			}));
		}
	}

	/** The wood of a sign. */
	private static List<BakedQuad> draw(BlockState state, PixelGrid pixels, BakedQuad.MaterialInfo material) {
		boolean standing = state.getBlock() instanceof StandingSignBlock;
		// Which way the writing faces, and which way it reads.
		double angle = standing ? state.getValue(StandingSignBlock.ROTATION) * Math.PI / 8.0 : 0.0;
		Direction facing = standing ? null : state.getValue(WallSignBlock.FACING);
		float frontX = standing ? (float) -Math.sin(angle) : facing.getStepX();
		float frontZ = standing ? (float) Math.cos(angle) : facing.getStepZ();
		int top = standing ? 16 : 12;

		List<BakedQuad> quads = new ArrayList<>();
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			if (!pixels.isFilled(i)) {
				continue;
			}
			int x = i & 15;
			int y = i >> 8;
			int z = i >> 4 & 15;
			boolean post = standing && y < 8;
			int column = Math.clamp(Mth.floor((x - 7.5F) * frontZ - (z - 7.5F) * frontX + 8.0F), 0, 15);
			int row = Math.max(0, top - 1 - y);
			for (Direction side : Direction.values()) {
				int nextX = x + side.getStepX();
				int nextY = y + side.getStepY();
				int nextZ = z + side.getStepZ();
				if (((nextX | nextY | nextZ) & ~15) == 0 && pixels.isFilled(nextX, nextY, nextZ)) {
					continue;
				}
				// The corner of the piece of picture this face shows, and its size.
				float u;
				float v;
				float width = TEXEL;
				float height = TEXEL;
				float towards = side.getStepX() * frontX + side.getStepZ() * frontZ;
				if (post) {
					u = 28.0F + (x + z & 1);
					v = (7 - y) * 14.0F / 8.0F;
					width = 1.0F;
					height = 14.0F / 8.0F;
				} else if (side.getAxis().isVertical()) {
					u = column * TEXEL;
					v = side == Direction.UP ? 0.0F : 28.0F;
					height = 2.0F;
				} else {
					u = towards > 0.1F ? column * TEXEL : towards < -0.1F ? (15 - column) * TEXEL : 24.0F;
					v = (towards < -0.1F ? 16.0F : 2.0F) + row * TEXEL;
				}
				quads.add(face(material, x, y, z, side, u, v, width, height));
			}
		}
		return quads;
	}

	private static BakedQuad face(BakedQuad.MaterialInfo material, int x, int y, int z, Direction side, float u, float v, float width, float height) {
		TextureAtlasSprite sprite = material.sprite();
		// To the right and downwards, as someone looking at this face sees it.
		int rightX = side.getAxis().isVertical() ? 1 : side.getStepZ();
		int rightZ = side.getAxis().isVertical() ? 0 : -side.getStepX();
		int downY = side.getAxis().isVertical() ? 0 : -1;
		int downZ = side.getAxis().isVertical() ? side.getStepY() : 0;
		int[] corners = new int[4 * Quads.CORNER];
		for (int i = 0; i < 4; i++) {
			int right = i < 2 ? -1 : 1;
			int down = i == 0 || i == 3 ? -1 : 1;
			Quads.set(corners, i, 0, (x + 0.5F + (side.getStepX() + right * rightX) * 0.5F) / 16.0F);
			Quads.set(corners, i, 1, (y + 0.5F + (side.getStepY() + down * downY) * 0.5F) / 16.0F);
			Quads.set(corners, i, 2, (z + 0.5F + (side.getStepZ() + right * rightZ + down * downZ) * 0.5F) / 16.0F);
			Quads.set(corners, i, Quads.U, sprite.getU((u + (right + 1) / 2 * width) / PICTURE));
			Quads.set(corners, i, Quads.V, sprite.getV((v + (down + 1) / 2 * height) / PICTURE));
			corners[i * Quads.CORNER + Quads.COLOR] = -1;
		}
		return Quads.of(corners, side, material);
	}
}
