package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.QuadInstance;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.util.ARGB;
import org.jetbrains.annotations.Nullable;

/**
 * What one of our faces has besides a texture: a colour, and shadows and light at each of its corners. The game's own
 * faces have none of that, see BakedQuadMixin.
 *
 * @param shades how bright each corner is, up to 255
 * @param lights packed like all light of the game, or null when it is up to the game
 * @param only whether nothing else lights it. The game would light a face inside a container with what is outside the block.
 * @param whole the bigger face this is a part of, or null
 */
public record Look(int color, int[] shades, @Nullable int[] lights, boolean only, @Nullable Whole whole) {
	private static final int[] BRIGHT = {255, 255, 255, 255};
	private static final ThreadLocal<QuadInstance> COPY = ThreadLocal.withInitial(QuadInstance::new);

	/** Implemented by every face of the game. */
	public interface Holder {
		@Nullable
		Look shrinkbeyond$look();

		void shrinkbeyond$setLook(Look look);
	}

	/** Where on the side of a block the face is that another one is a part of. A part is lit like the whole face. */
	public record Whole(float left, float bottom, float right, float top) {
		/** How far over the whole face a spot is, from 0 on its left to 1. */
		float across(float at) {
			return (at - this.left) / (this.right - this.left);
		}

		float along(float at) {
			return (at - this.bottom) / (this.top - this.bottom);
		}
	}

	@Nullable
	public static Look of(BakedQuad quad) {
		return ((Holder) (Object) quad).shrinkbeyond$look();
	}

	/** Gives a face a look of its own, unless it is just like any other. */
	static BakedQuad give(BakedQuad quad, int color, int[] shades, @Nullable int[] lights, boolean only, @Nullable Whole whole) {
		boolean bright = shades[0] == 255 && shades[1] == 255 && shades[2] == 255 && shades[3] == 255;
		if (color != -1 || !bright || lights != null || only || whole != null) {
			((Holder) (Object) quad).shrinkbeyond$setLook(new Look(color, bright ? BRIGHT : shades, lights, only, whole));
		}
		return quad;
	}

	/** Adds what a face has of its own to what the game came up with for it. */
	public static void addTo(BakedQuad quad, QuadInstance corners) {
		Look look = of(quad);
		if (look == null) {
			return;
		}
		corners.setColor(ARGB.multiply(corners.getColor(), look.color));
		for (int i = 0; i < 4; i++) {
			if (look.shades[i] < 255) {
				corners.setBrightness(i, (short) (corners.getBrightness(i) * look.shades[i] / 255));
			}
			if (look.lights != null) {
				corners.setLightCoords(i, InnerLight.brighter(corners.getLightCoords(i), look.lights[i]));
			}
		}
	}

	/** The same, for when the game goes on to use its own for the next face. */
	public static QuadInstance over(BakedQuad quad, QuadInstance corners) {
		if (of(quad) == null) {
			return corners;
		}
		QuadInstance copy = COPY.get();
		copy.setColor(corners.getColor());
		copy.setOverlayCoords(corners.overlayCoords());
		for (int i = 0; i < 4; i++) {
			copy.setBrightness(i, corners.getBrightness(i));
			copy.setLightCoords(i, corners.getLightCoords(i));
		}
		addTo(quad, copy);
		return copy;
	}
}
