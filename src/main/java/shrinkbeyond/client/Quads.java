package shrinkbeyond.client;

import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Takes the faces of models apart and puts new ones together. In between, a face is a list of numbers, seven for each of
 * its corners: the position, the colour, the place on the texture and the light.
 */
final class Quads {
	/** How many numbers a corner has. */
	static final int CORNER = 7;
	/** Where the colour and the light are among them. The place on the texture is in between. */
	static final int COLOR = 3;
	static final int U = 4;
	static final int V = 5;
	static final int LIGHT = 6;

	private Quads() {
	}

	static int[] corners(BakedQuad quad) {
		int[] corners = new int[4 * CORNER];
		Look look = Look.of(quad);
		for (int i = 0; i < 4; i++) {
			Vector3fc spot = quad.position(i);
			int at = i * CORNER;
			corners[at] = Float.floatToRawIntBits(spot.x());
			corners[at + 1] = Float.floatToRawIntBits(spot.y());
			corners[at + 2] = Float.floatToRawIntBits(spot.z());
			corners[at + COLOR] = look == null ? -1 : shaded(look.color(), look.shades()[i] / 255.0F);
			corners[at + U] = Float.floatToRawIntBits(UVPair.unpackU(quad.packedUV(i)));
			corners[at + V] = Float.floatToRawIntBits(UVPair.unpackV(quad.packedUV(i)));
			corners[at + LIGHT] = look == null || look.lights() == null ? 0 : look.lights()[i];
		}
		return corners;
	}

	static float at(int[] corners, int corner, int value) {
		return Float.intBitsToFloat(corners[corner * CORNER + value]);
	}

	static void set(int[] corners, int corner, int value, float to) {
		corners[corner * CORNER + value] = Float.floatToRawIntBits(to);
	}

	/** A colour with a shadow on it. */
	static int shaded(int color, float light) {
		int red = (int) ((color >> 16 & 255) * light);
		int green = (int) ((color >> 8 & 255) * light);
		int blue = (int) ((color & 255) * light);
		return 0xFF000000 | red << 16 | green << 8 | blue;
	}

	static BakedQuad of(int[] corners, Direction side, BakedQuad.MaterialInfo material) {
		return of(corners, side, material, false, null);
	}

	/** Another face made out of one, with the same material and what it has of its own. */
	static BakedQuad like(BakedQuad quad, int[] corners, Direction side) {
		Look look = Look.of(quad);
		return of(corners, side, quad.materialInfo(), look != null && look.only(), look == null ? null : look.whole());
	}

	static BakedQuad of(int[] corners, Direction side, BakedQuad.MaterialInfo material, boolean only, @Nullable Look.Whole whole) {
		BakedQuad quad = new BakedQuad(
			spot(corners, 0), spot(corners, 1), spot(corners, 2), spot(corners, 3),
			texture(corners, 0), texture(corners, 1), texture(corners, 2), texture(corners, 3), side, material
		);
		// A face has one colour, and each corner a shadow on that.
		int color = 0xFF000000;
		int light = 0;
		for (int i = 0; i < 4; i++) {
			int own = corners[i * CORNER + COLOR];
			color = 0xFF000000 | Math.max(color & 0xFF0000, own & 0xFF0000) | Math.max(color & 0xFF00, own & 0xFF00) | Math.max(color & 0xFF, own & 0xFF);
			light |= corners[i * CORNER + LIGHT];
		}
		return Look.give(quad, color, shades(corners, color), light == 0 ? null : lights(corners), only, whole);
	}

	private static int[] shades(int[] corners, int color) {
		int shift = (color >> 8 & 255) >= Math.max(color >> 16 & 255, color & 255) ? 8 : (color >> 16 & 255) >= (color & 255) ? 16 : 0;
		int most = Math.max(1, color >> shift & 255);
		int[] shades = new int[4];
		for (int i = 0; i < 4; i++) {
			shades[i] = Math.round((corners[i * CORNER + COLOR] >> shift & 255) * 255.0F / most);
		}
		return shades;
	}

	private static int[] lights(int[] corners) {
		return new int[] {corners[LIGHT], corners[CORNER + LIGHT], corners[2 * CORNER + LIGHT], corners[3 * CORNER + LIGHT]};
	}

	private static Vector3f spot(int[] corners, int corner) {
		return new Vector3f(at(corners, corner, 0), at(corners, corner, 1), at(corners, corner, 2));
	}

	private static long texture(int[] corners, int corner) {
		return UVPair.pack(at(corners, corner, U), at(corners, corner, V));
	}

	static TextureAtlasSprite sprite(BakedQuad quad) {
		return quad.materialInfo().sprite();
	}

	/** The same material, for a face that has its colour already. */
	static BakedQuad.MaterialInfo colored(BakedQuad.MaterialInfo material) {
		return !material.isTinted() ? material : new BakedQuad.MaterialInfo(
			material.sprite(), material.layer(), material.itemRenderType(), material.itemGlintRenderType(), material.itemGlintSpecialRenderType(),
			-1, material.shadeDirectionOverride(), material.lightEmission()
		);
	}

	/** What lies over something else, like the grass on the side of dirt, has to be drawn after it. */
	static int order(BakedQuad quad) {
		return quad.materialInfo().layer() == ChunkSectionLayer.SOLID ? 0 : 1;
	}
}
