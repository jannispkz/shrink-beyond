package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.pixel.PixelGrid;

/**
 * Standing and wall signs, drawn as the very pixels tiny players bump into and dig, with the picture of the sign's own
 * wood on them. Hanging signs fill whole pixels already.
 */
public final class PixelSign {
	/** The size of the picture a sign is painted with. */
	private static final float WIDE = 64.0F;
	private static final float HIGH = 32.0F;
	/** Each pixel of the board shows this much of the picture, both ways. */
	private static final float TEXEL = 1.5F;

	/** The one being drawn right now, when it is drawn from pixels. */
	@Nullable
	private static BlockState current;

	private PixelSign() {
	}

	/** Draws the wood of a sign, with the pose at the corner of its block. */
	public static void draw(SignBlockEntity sign, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
		BlockState state = sign.getBlockState();
		boolean standing = state.getBlock() instanceof StandingSignBlock;
		if (sign.getLevel() == null || !standing && !(state.getBlock() instanceof WallSignBlock)) {
			return;
		}
		current = state;
		PixelGrid pixels = Shells.pixels(sign.getLevel(), sign.getBlockPos(), state);
		VertexConsumer out = Sheets.getSignMaterial(((SignBlock) state.getBlock()).type()).buffer(buffers, RenderType::entityCutoutNoCull);

		// Which way the writing faces, and which way it reads.
		double angle = standing ? state.getValue(StandingSignBlock.ROTATION) * Math.PI / 8.0 : 0.0;
		Direction facing = standing ? null : state.getValue(WallSignBlock.FACING);
		float frontX = standing ? (float) -Math.sin(angle) : facing.getStepX();
		float frontZ = standing ? (float) Math.cos(angle) : facing.getStepZ();
		int top = standing ? 16 : 12;

		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			if (!pixels.isFilled(i)) {
				continue;
			}
			int x = i & 15;
			int y = i >> 8;
			int z = i >> 4 & 15;
			boolean post = standing && y < 8;
			int column = Mth.clamp(Mth.floor((x - 7.5F) * frontZ - (z - 7.5F) * frontX + 8.0F), 0, 15);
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
					u = 2.0F + (x + z & 1);
					v = 16.0F + (7 - y) * 14.0F / 8.0F;
					width = 1.0F;
					height = 14.0F / 8.0F;
				} else if (side.getAxis().isVertical()) {
					u = (side == Direction.UP ? 2.0F : 26.0F) + column * TEXEL;
					v = 0.0F;
					height = 2.0F;
				} else {
					u = towards > 0.1F ? 2.0F + column * TEXEL : towards < -0.1F ? 28.0F + (15 - column) * TEXEL : 0.0F;
					v = 2.0F + row * TEXEL;
				}
				face(out, pose.last(), x, y, z, side, u, v, width, height, light, overlay);
			}
		}
	}

	private static void face(
		VertexConsumer out, PoseStack.Pose pose, int x, int y, int z, Direction side,
		float u, float v, float width, float height, int light, int overlay
	) {
		// To the right and downwards, as someone looking at this face sees it.
		int rightX = side.getAxis().isVertical() ? 1 : side.getStepZ();
		int rightZ = side.getAxis().isVertical() ? 0 : -side.getStepX();
		int downY = side.getAxis().isVertical() ? 0 : -1;
		int downZ = side.getAxis().isVertical() ? side.getStepY() : 0;
		int[][] corners = {{-1, -1}, {-1, 1}, {1, 1}, {1, -1}};
		for (int[] corner : corners) {
			int right = corner[0];
			int down = corner[1];
			float px = x + 0.5F + (side.getStepX() + right * rightX) * 0.5F;
			float py = y + 0.5F + (side.getStepY() + down * downY) * 0.5F;
			float pz = z + 0.5F + (side.getStepZ() + right * rightZ + down * downZ) * 0.5F;
			out.addVertex(pose, px / 16.0F, py / 16.0F, pz / 16.0F)
				.setColor(-1)
				.setUv((u + (right + 1) / 2 * width) / WIDE, (v + (down + 1) / 2 * height) / HIGH)
				.setOverlay(overlay)
				.setLight(light)
				.setNormal(pose, side.getStepX(), side.getStepY(), side.getStepZ());
		}
	}

	/** Whether the wood of the sign being drawn is already there. */
	public static boolean isDrawn() {
		return current != null;
	}

	/** Puts the writing on the front of the pixels. */
	public static Vec3 textOffset(Vec3 normal) {
		if (current == null) {
			return normal;
		}
		boolean standing = current.getBlock() instanceof StandingSignBlock;
		// Turned between straight directions, the pixels step out further.
		boolean straight = !standing || current.getValue(StandingSignBlock.ROTATION) % 4 == 0;
		return new Vec3(normal.x, (standing ? 4.0 : 5.0) / 16.0, (straight ? 1.02 : 1.48) / 16.0);
	}

	public static void end() {
		current = null;
	}
}
