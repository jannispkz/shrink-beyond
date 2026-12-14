package shrinkbeyond.pixel;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Little sand, gravel and the like around a tiny head choke, as the big ones do around a big one. */
public final class LittleChoking {
	private LittleChoking() {
	}

	/** Whether a pixel of this block that would choke anyone is where this head is. */
	public static boolean chokes(BlockGetter level, BlockPos pos, AABB head) {
		if (!(level.getBlockEntity(pos) instanceof PixelBlockEntity pixels)) {
			return false;
		}
		AABB inside = head.move(-pos.getX(), -pos.getY(), -pos.getZ());
		for (int y = first(inside.minY); y <= last(inside.maxY); y++) {
			for (int z = first(inside.minZ); z <= last(inside.maxZ); z++) {
				for (int x = first(inside.minX); x <= last(inside.maxX); x++) {
					if (pixels.grid().get(x, y, z).isSuffocating(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) {
						return true;
					}
				}
			}
		}
		return false;
	}

	/** What is right in front of the eyes of someone whose head is inside a pixel that cannot be seen through, or null. */
	@Nullable
	public static BlockState blocksView(BlockGetter level, Vec3 eyes) {
		BlockPos pixel = BlockPos.containing(eyes.scale(PixelGrid.SIZE));
		if (!(level.getBlockEntity(PixelLevel.blockOf(pixel)) instanceof PixelBlockEntity pixels)) {
			return null;
		}
		BlockState state = pixels.grid().get(pixel.getX() & 15, pixel.getY() & 15, pixel.getZ() & 15);
		return state.getRenderShape() != RenderShape.INVISIBLE && state.isViewBlocking(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, new AABB(BlockPos.ZERO)) ? state : null;
	}

	private static int first(double edge) {
		return Math.max(0, (int) Math.floor(edge * PixelGrid.SIZE));
	}

	private static int last(double edge) {
		return Math.min(PixelGrid.SIZE - 1, (int) Math.ceil(edge * PixelGrid.SIZE) - 1);
	}
}
