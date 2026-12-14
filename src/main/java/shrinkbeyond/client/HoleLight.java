package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.QuadInstance;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import shrinkbeyond.interact.Hideouts;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.pixel.Pixels;

/**
 * The walls inside a barrel only have their own light. And the game has none for a face against a solid block, but
 * through the holes in a barrel it can be seen.
 */
public final class HoleLight {
	private HoleLight() {
	}

	/** Changes the light the game found for a face where it can be seen through a hole next to it. */
	public static void shineOn(BakedQuad quad, QuadInstance corners, BlockAndTintGetter level, BlockPos pos) {
		Look look = Look.of(quad);
		if (look != null && look.only()) {
			corners.setLightCoords(0);
			return;
		}
		Direction side = quad.direction();
		if (!isOnSide(quad, side)) {
			return;
		}
		BlockPos next = pos.relative(side);
		BlockState other = level.getBlockState(next);
		if (Hideouts.isHidingPlace(other) && Shells.isChanged(level, next, other)) {
			int through = ShellLight.of(level, next, Shells.pixels(level, next, other)).through(side.getOpposite());
			if (through >= 0) {
				corners.setLightCoords(through);
			}
		} else if (TinyShapes.opensOn(Pixels.before(level, next, other), side.getOpposite())
			|| Shells.isHive(other) && Shells.isChanged(level, next, other)) {
			// What is seen through a hollow block is as dim as the room in it, and not black.
			corners.setLightCoords(RoomLight.at(level, next));
			Direction shade = quad.materialInfo().shadeDirectionOverride();
			corners.setBrightness((short) (255 * level.cardinalLighting().byFace(shade == null ? side : shade) * PixelModel.HOLLOW_SHADE));
		}
	}

	private static boolean isOnSide(BakedQuad quad, Direction side) {
		float at = quad.position0().get(side.getAxis().ordinal());
		return Math.abs(at - (side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.0F : 0.0F)) < 0.001F;
	}
}
