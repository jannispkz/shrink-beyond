package shrinkbeyond.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import shrinkbeyond.pixel.Pixels;

/** The game knows no light inside a solid block, so hollow ones get theirs from around them. */
public final class RoomLight {
	private static final int DARKEST = 4;

	private RoomLight() {
	}

	/** Packed like all light of the game: a good bit darker than the brightest spot next to it, but never black. */
	public static int at(BlockAndTintGetter level, BlockPos pos) {
		int block = 0;
		int sky = 0;
		for (Direction direction : Direction.values()) {
			BlockPos next = pos.relative(direction);
			if (Pixels.isStillSolid(level, next, level.getBlockState(next))) {
				continue;
			}
			block = Math.max(block, level.getBrightness(LightLayer.BLOCK, next));
			sky = Math.max(sky, level.getBrightness(LightLayer.SKY, next));
		}
		return LightTexture.pack(Math.max(DARKEST, block - 3), Math.max(0, sky - 6));
	}

	/**
	 * The light on the walls inside a room. The ones facing the open get as much as the game gives to the side of a full
	 * block there. Digging into the room or into a block next to it does not change that.
	 *
	 * @param room what the block is, or was before anyone dug into it
	 */
	static ShellLight on(BlockAndTintGetter level, BlockPos pos, BlockState room) {
		boolean full = room.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		int[] walls = new int[6];
		for (Direction side : Direction.values()) {
			BlockPos from = full ? pos.relative(side) : pos;
			walls[side.ordinal()] = full && Pixels.isStillSolid(level, from, level.getBlockState(from)) ? 0 : LevelRenderer.getLightColor(level, room, from);
		}
		return ShellLight.even(at(level, pos), walls);
	}
}
