package shrinkbeyond.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.size.TinySize;

/**
 * Shadows for a world of little blocks. The game only draws them on whole blocks, and so straight through what is built
 * inside of one: someone on the roof of a little tent had their shadow on the grass in it. These lie on whatever is
 * under each pixel, and on that only.
 */
public final class LittleShadow {
	private static final double PIXEL = 1.0 / PixelGrid.SIZE;
	/** Bigger shadows than this would take too many pixels. */
	private static final float WIDEST = 1.5F;
	/** How far down a shadow falls, for something of normal size. It fades on the way. */
	private static final double DEEPEST = 1.5;
	/** In shade this dark there are no shadows. */
	private static final int DARK = 3;
	private static final double NONE = Double.NEGATIVE_INFINITY;
	/** The spots a shadow is made of, by how many pixels long they are. No block is longer. */
	private static final VoxelShape[] ROWS = new VoxelShape[PixelGrid.SIZE + 1];

	static {
		for (int length = 1; length < ROWS.length; length++) {
			ROWS[length] = Shapes.box(0.0, 0.0, 0.0, length * PIXEL, PIXEL, PIXEL);
		}
	}

	private LittleShadow() {
	}

	/** Takes over the shadow of something tiny, or of anything that stands on little blocks. Returns false for all others. */
	public static boolean cast(EntityRenderState state, Entity entity, float strength, Level level) {
		float radius = state.shadowRadius;
		double scale = !TinySize.fitsInTinyPlaces(entity) ? 1.0 : entity instanceof LivingEntity body ? body.getScale() : TinySize.TINY_SCALE;
		double x = state.x;
		double y = state.y;
		double z = state.z;
		double lowest = y - DEEPEST * scale;
		if (radius > WIDEST || scale >= 1.0 && !isOnLittleBlocks(level, x, y, z, lowest, radius)) {
			return false;
		}

		CollisionContext context = CollisionContext.of(entity);
		Map<BlockPos, List<AABB>> known = new HashMap<>();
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
					lay(state, level, shade, start, pixelX - start, height, pixelZ);
				}
				start = pixelX;
				height = here;
			}
		}
		return true;
	}

	private static boolean isOnLittleBlocks(Level level, double x, double y, double z, double lowest, double radius) {
		for (BlockPos pos : BlockPos.betweenClosed(
			Mth.floor(x - radius), Mth.floor(lowest), Mth.floor(z - radius), Mth.floor(x + radius), Mth.floor(y), Mth.floor(z + radius))) {
			if (level.getBlockState(pos).getBlock() instanceof PixelBlock) {
				return true;
			}
		}
		return false;
	}

	/** The top of what is under this spot, or {@link #NONE} next to a wall and where it goes down too far. */
	private static double ground(Level level, CollisionContext context, Map<BlockPos, List<AABB>> known, double x, double y, double z, double lowest) {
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

	private static List<AABB> boxes(Level level, CollisionContext context, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		List<AABB> boxes = new ArrayList<>();
		if (!state.isAir() && state.getRenderShape() != RenderShape.INVISIBLE) {
			state.getCollisionShape(level, pos, context).toAabbs().forEach(box -> boxes.add(box.move(pos)));
		}
		return boxes;
	}

	private static void lay(EntityRenderState state, Level level, float shade, int pixelX, int length, double height, int pixelZ) {
		BlockPos above = BlockPos.containing((pixelX + length / 2.0) * PIXEL, height + 0.1 * PIXEL, (pixelZ + 0.5) * PIXEL);
		int light = level.getMaxLocalRawBrightness(above);
		float dark = Math.min(1.0F, shade * 0.5F * Lightmap.getBrightness(level.dimensionType(), light));
		if (light > DARK && dark > 0.0F) {
			state.shadowPieces.add(new EntityRenderState.ShadowPiece(
				(float) (pixelX * PIXEL - state.x), (float) (height - state.y), (float) (pixelZ * PIXEL - state.z), ROWS[length], dark
			));
		}
	}
}
