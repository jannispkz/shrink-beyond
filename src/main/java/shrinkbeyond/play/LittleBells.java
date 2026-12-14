package shrinkbeyond.play;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;

/**
 * A bell made of a single pixel. The hidden world rings it, by the game's own rules, and everyone who sees it is told
 * so that it swings.
 */
public final class LittleBells {
	/** When each bell that someone sees started swinging, only kept by clients. */
	private static final Map<PixelBlockEntity, Map<Integer, Swing>> SWINGS = new WeakHashMap<>();

	public record Swing(long since, Direction side) {
	}

	private LittleBells() {
	}

	/** How a bell hangs when it is put up like this, as a big one does. */
	static BlockState turned(BlockState state, Direction face, Direction ahead, PixelLevel pixels, BlockPos at) {
		if (face.getAxis().isVertical()) {
			return state
				.setValue(BellBlock.ATTACHMENT, face == Direction.DOWN ? BellAttachType.CEILING : BellAttachType.FLOOR)
				.setValue(BellBlock.FACING, ahead);
		}
		boolean between = isSturdy(pixels, at.relative(face), face.getOpposite()) && isSturdy(pixels, at.relative(face.getOpposite()), face);
		BlockState onWall = state
			.setValue(BellBlock.FACING, face.getOpposite())
			.setValue(BellBlock.ATTACHMENT, between ? BellAttachType.DOUBLE_WALL : BellAttachType.SINGLE_WALL);
		if (onWall.canSurvive(pixels, at)) {
			return onWall;
		}
		return onWall.setValue(BellBlock.ATTACHMENT, isSturdy(pixels, at.below(), Direction.UP) ? BellAttachType.FLOOR : BellAttachType.CEILING);
	}

	private static boolean isSturdy(PixelLevel pixels, BlockPos at, Direction side) {
		return pixels.getBlockState(at).isFaceSturdy(pixels, at, side);
	}

	/** Tells everyone nearby. A block event only carries two bytes, so the pixel and the side are split over them. */
	public static void rang(PixelBlockEntity pixels, int index, Direction side) {
		Level level = pixels.getLevel();
		level.blockEvent(pixels.getBlockPos(), pixels.getBlockState().getBlock(), index & 255, index >> 8 | side.get2DDataValue() << 4);
	}

	/** The block event of {@link #rang}, on the server to send it on and on clients to start the swing. */
	public static boolean heard(Level level, BlockPos pos, int low, int high) {
		if (level.isClientSide() && level.getBlockEntity(pos) instanceof PixelBlockEntity pixels) {
			int index = (low | (high & 15) << 8) % PixelGrid.VOLUME;
			SWINGS.computeIfAbsent(pixels, key -> new HashMap<>()).put(index, new Swing(level.getGameTime(), Direction.from2DDataValue(high >> 4)));
		}
		return true;
	}

	/** The last time the bell at this pixel was rung, or null. */
	@Nullable
	public static Swing swing(PixelBlockEntity pixels, int index) {
		Map<Integer, Swing> swings = SWINGS.get(pixels);
		return swings == null ? null : swings.get(index);
	}
}
