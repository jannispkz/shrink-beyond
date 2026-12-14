package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.size.TinySize;

/**
 * Shadows for a world of little blocks. The game only draws them on whole blocks, and so straight through what is built
 * inside of one: someone on the roof of a little tent had their shadow on the grass in it. These lie on whatever is
 * under each pixel, and on that only.
 */
public final class LittleShadow {
	private static final RenderType LOOK = RenderType.entityShadow(ResourceLocation.withDefaultNamespace("textures/misc/shadow.png"));
	private static final double PIXEL = 1.0 / PixelGrid.SIZE;
	/** Bigger shadows than this would take too many pixels. */
	private static final float WIDEST = 1.5F;
	/** How far down a shadow falls, for something of normal size. It fades on the way. */
	private static final double DEEPEST = 1.5;
	/** In shade this dark there are no shadows. */
	private static final int DARK = 3;
	private static final double NONE = Double.NEGATIVE_INFINITY;

	private LittleShadow() {
	}

	/** Draws the shadow of something tiny, or of anything that stands on little blocks. Returns false for all others. */
	public static boolean draw(PoseStack stack, MultiBufferSource buffers, Entity entity, float strength, float partialTick, LevelReader level, float radius) {
		double scale = !TinySize.fitsInTinyPlaces(entity) ? 1.0 : entity instanceof LivingEntity body ? body.getScale() : TinySize.TINY_SCALE;
		double x = Mth.lerp(partialTick, entity.xOld, entity.getX());
		double y = Mth.lerp(partialTick, entity.yOld, entity.getY());
		double z = Mth.lerp(partialTick, entity.zOld, entity.getZ());
		double lowest = y - DEEPEST * scale;
		if (radius > WIDEST || scale >= 1.0 && !isOnLittleBlocks(level, x, y, z, lowest, radius)) {
			return false;
		}

		CollisionContext context = CollisionContext.of(entity);
		Map<BlockPos, List<AABB>> known = new HashMap<>();
		VertexConsumer buffer = buffers.getBuffer(LOOK);
		PoseStack.Pose pose = stack.last();
		int fromX = Mth.floor((x - radius) / PIXEL);
		int toX = Mth.floor((x + radius) / PIXEL);
		for (int pixelZ = Mth.floor((z - radius) / PIXEL); pixelZ <= Mth.floor((z + radius) / PIXEL); pixelZ++) {
			// Neighbours at the same height are drawn as one.
			int start = fromX;
			double height = NONE;
			for (int pixelX = fromX; pixelX <= toX + 1; pixelX++) {
				double here = pixelX > toX ? NONE : ground(level, context, known, (pixelX + 0.5) * PIXEL, y, (pixelZ + 0.5) * PIXEL, lowest);
				if (here == height && (pixelX & 15) != 0) {
					continue;
				}
				if (height != NONE) {
					float shade = (float) (strength - (y - height) * 0.5 / scale);
					lay(pose, buffer, level, shade, start * PIXEL, pixelX * PIXEL, height, pixelZ * PIXEL, x, y, z, radius);
				}
				start = pixelX;
				height = here;
			}
		}
		return true;
	}

	private static boolean isOnLittleBlocks(LevelReader level, double x, double y, double z, double lowest, double radius) {
		for (BlockPos pos : BlockPos.betweenClosed(
			Mth.floor(x - radius), Mth.floor(lowest), Mth.floor(z - radius), Mth.floor(x + radius), Mth.floor(y), Mth.floor(z + radius))) {
			if (level.getBlockState(pos).getBlock() instanceof PixelBlock) {
				return true;
			}
		}
		return false;
	}

	/** The top of what is under this spot, or {@link #NONE} next to a wall and where it goes down too far. */
	private static double ground(LevelReader level, CollisionContext context, Map<BlockPos, List<AABB>> known, double x, double y, double z, double lowest) {
		double feet = y + 0.1 * PIXEL;
		for (int blockY = Mth.floor(feet); blockY >= Mth.floor(lowest) - 1; blockY--) {
			BlockPos pos = new BlockPos(Mth.floor(x), blockY, Mth.floor(z));
			double top = NONE;
			for (AABB box : known.computeIfAbsent(pos, at -> boxes(level, context, at))) {
				if (x < box.minX || x > box.maxX || z < box.minZ || z > box.maxZ || box.minY > feet) {
					continue;
				}
				if (box.maxY > feet) {
					return NONE;
				}
				top = Math.max(top, box.maxY);
			}
			if (top != NONE) {
				return top < lowest ? NONE : top;
			}
		}
		return NONE;
	}

	private static List<AABB> boxes(LevelReader level, CollisionContext context, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		List<AABB> boxes = new ArrayList<>();
		if (!state.isAir() && state.getRenderShape() != RenderShape.INVISIBLE) {
			state.getCollisionShape(level, pos, context).toAabbs().forEach(box -> boxes.add(box.move(pos)));
		}
		return boxes;
	}

	private static void lay(PoseStack.Pose pose, VertexConsumer buffer, LevelReader level, float shade,
		double fromX, double toX, double height, double fromZ, double x, double y, double z, float radius) {
		BlockPos above = BlockPos.containing((fromX + toX) / 2.0, height + 0.1 * PIXEL, fromZ + PIXEL / 2.0);
		int light = level.getMaxLocalRawBrightness(above);
		float dark = Math.min(1.0F, shade * 0.5F * LightTexture.getBrightness(level.dimensionType(), light));
		if (light <= DARK || dark <= 0.0F) {
			return;
		}
		int colour = FastColor.ARGB32.color(Mth.floor(dark * 255.0F), 255, 255, 255);
		float left = (float) (fromX - x);
		float right = (float) (toX - x);
		float up = (float) (height - y);
		float back = (float) (fromZ - z);
		float front = (float) (fromZ + PIXEL - z);
		corner(pose, buffer, colour, left, up, back, radius);
		corner(pose, buffer, colour, left, up, front, radius);
		corner(pose, buffer, colour, right, up, front, radius);
		corner(pose, buffer, colour, right, up, back, radius);
	}

	private static void corner(PoseStack.Pose pose, VertexConsumer buffer, int colour, float x, float y, float z, float radius) {
		buffer.addVertex(pose, x, y, z).setColor(colour).setUv(-x / 2.0F / radius + 0.5F, -z / 2.0F / radius + 0.5F)
			.setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0.0F, 1.0F, 0.0F);
	}
}
