package shrinkbeyond.pixel;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Little flames, which burn whoever is small enough to be in one. */
public final class TinyFlames {
	private TinyFlames() {
	}

	/** The little flame something with this box stands in, or null when there is none. */
	@Nullable
	public static BlockState in(BlockGetter level, AABB box) {
		AABB pixels = new AABB(box.getMinPosition().scale(PixelGrid.SIZE), box.getMaxPosition().scale(PixelGrid.SIZE)).deflate(1.0E-6);
		for (BlockPos pixel : BlockPos.betweenClosed(
			BlockPos.containing(pixels.minX, pixels.minY, pixels.minZ), BlockPos.containing(pixels.maxX, pixels.maxY, pixels.maxZ)
		)) {
			if (level.getBlockEntity(PixelLevel.blockOf(pixel)) instanceof PixelBlockEntity entity) {
				BlockState state = entity.grid().get(pixel.getX() & 15, pixel.getY() & 15, pixel.getZ() & 15);
				if (state.getBlock() instanceof BaseFireBlock) {
					return state;
				}
			}
		}
		return null;
	}
}
