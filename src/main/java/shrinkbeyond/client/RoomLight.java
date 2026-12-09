package shrinkbeyond.client;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.LightLayer;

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
			block = Math.max(block, level.getBrightness(LightLayer.BLOCK, next));
			sky = Math.max(sky, level.getBrightness(LightLayer.SKY, next));
		}
		return LightTexture.pack(Math.max(DARKEST, block - 3), Math.max(0, sky - 6));
	}
}
