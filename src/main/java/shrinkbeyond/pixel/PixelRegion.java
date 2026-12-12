package shrinkbeyond.pixel;

import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** A cube of pixels inside one block. It snaps to its own size, so it never reaches into the next block. */
public record PixelRegion(BlockPos pos, int corner, int size) {
	public static final StreamCodec<RegistryFriendlyByteBuf, PixelRegion> STREAM_CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, PixelRegion::pos,
		ByteBufCodecs.VAR_INT, PixelRegion::corner,
		ByteBufCodecs.VAR_INT, PixelRegion::size,
		PixelRegion::new
	);

	/** The pixels being looked at. */
	public static PixelRegion lookedAt(BlockHitResult hit, int size) {
		return around(pixelAt(hit), size);
	}

	/** The empty space in front of the pixels being looked at. */
	public static PixelRegion inFrontOf(BlockHitResult hit, int size) {
		return around(pixelAt(hit).relative(hit.getDirection()), size);
	}

	/** Just the pixel at a position that counts pixels. */
	public static PixelRegion of(BlockPos pixel) {
		return around(pixel, 1);
	}

	/** The pixel being looked at, with a position that counts pixels. */
	private static BlockPos pixelAt(BlockHitResult hit) {
		Direction face = hit.getDirection();
		return BlockPos.containing(hit.getLocation().scale(PixelGrid.SIZE).subtract(face.getStepX() * 0.02, face.getStepY() * 0.02, face.getStepZ() * 0.02));
	}

	private static PixelRegion around(BlockPos pixel, int size) {
		int snap = 15 & -size;
		return new PixelRegion(PixelLevel.blockOf(pixel), PixelGrid.index(pixel.getX() & snap, pixel.getY() & snap, pixel.getZ() & snap), size);
	}

	/** The first pixel, with a position that counts pixels. */
	public BlockPos first() {
		return new BlockPos(this.pos.getX() << 4 | this.x(), this.pos.getY() << 4 | this.y(), this.pos.getZ() << 4 | this.z());
	}

	public boolean isValid() {
		return (this.size == 1 || this.size == 2 || this.size == 4 || this.size == 8)
			&& this.corner >= 0
			&& this.corner < PixelGrid.VOLUME
			&& ((this.x() | this.y() | this.z()) & this.size - 1) == 0;
	}

	public int x() {
		return this.corner & 15;
	}

	public int y() {
		return this.corner >> 8;
	}

	public int z() {
		return this.corner >> 4 & 15;
	}

	public void forEach(IntConsumer action) {
		for (int y = 0; y < this.size; y++) {
			for (int z = 0; z < this.size; z++) {
				for (int x = 0; x < this.size; x++) {
					action.accept(PixelGrid.index(this.x() + x, this.y() + y, this.z() + z));
				}
			}
		}
	}

	/** All its pixels, with positions that count pixels. */
	public List<BlockPos> pixels() {
		BlockPos first = this.first();
		int last = this.size - 1;
		return BlockPos.betweenClosedStream(first, first.offset(last, last, last)).map(BlockPos::immutable).toList();
	}

	public AABB box() {
		double pixel = 1.0 / PixelGrid.SIZE;
		Vec3 min = new Vec3(this.pos.getX() + this.x() * pixel, this.pos.getY() + this.y() * pixel, this.pos.getZ() + this.z() * pixel);
		return new AABB(min, min.add(this.size * pixel, this.size * pixel, this.size * pixel));
	}
}
