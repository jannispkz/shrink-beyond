package tinymod.client;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.stream.Stream;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import tinymod.size.TinySize;

/** Adds fine details to the shader that draws blocks, because players get very close to them. */
public final class PixelShader {
	private static final String MAIN = "void main()";
	private static final String POSITION = "vec3 pos = Position + ChunkOffset;";
	private static final String FOG = "linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor)";

	private static final float GAP = 1.0F / 72.0F;
	/** As wide as the real gaps that players can fall into. */
	private static final float WIDE_GAP = 1.0F / 16.0F;
	/** The game itself only uses the first twelve. */
	private static final int PLACE_UNIT = 13;
	private static final int BEFORE_UNIT = 14;
	private static final int SHADES_UNIT = 15;

	private static boolean plain;

	private PixelShader() {
	}

	/**
	 * @param lookup the code in the shader that reads the block texture
	 * @param atlas the name of the texture in that shader
	 * @param position the texture position in that shader
	 * @param gaps whether there are gaps between the pixels drawn with this shader
	 */
	public static String patch(String source, String lookup, String atlas, String position, boolean gaps) {
		if (!source.contains(lookup) || !source.contains(MAIN)) {
			return source;
		}
		return source
			.replace(lookup, "tinymod_pixels(" + lookup + ", " + atlas + ", " + position + ")")
			.replace(FOG, "tinymod_arrive(" + FOG.replace("FogColor", "tinymod_fog(FogColor)") + ")")
			.replace(MAIN, read().replace("HAS_GAPS", String.valueOf(gaps)) + MAIN);
	}

	/** Passes on where in the world each point is, which the other half of the shader needs to know. */
	public static String patchVertices(String source) {
		return source.replace(MAIN, "out vec3 tinymod_position;\nout vec3 tinymod_pixel;\n\n" + MAIN)
			.replace(POSITION, POSITION + "\n    tinymod_position = pos;\n    tinymod_pixel = Position * 16.0;");
	}

	public static boolean canPatchVertices(String source) {
		return source.contains(MAIN) && source.contains(POSITION);
	}

	private static String read() {
		try (InputStream file = PixelShader.class.getResourceAsStream("/assets/tinymod/shaders/pixels.glsl")) {
			return new String(file.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException exception) {
			throw new UncheckedIOException(exception);
		}
	}

	/**
	 * Called before blocks are drawn.
	 *
	 * @param inGap whether a single pixel is as big as a whole land
	 * @param haze how much of the fog looks like the place the player got too small for, from 0 to 1
	 */
	static void prepare(Camera camera, boolean inGap, float haze) {
		double scale = plain ? 1.0 : TinySize.scaleOf(camera.getEntity());
		Panorama before = TravelView.before();
		Panorama place = OldPlace.pictures();
		float gap = Mth.lerp(Math.max(HipKeys.gapWidth(), TravelView.gapWidth()), GAP, WIDE_GAP);
		bind(PLACE_UNIT, place == null ? 0 : place.texture());
		bind(BEFORE_UNIT, before == null ? 0 : before.texture());
		bind(SHADES_UNIT, PixelShades.texture());

		int current = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
		Stream.of(
			GameRenderer.getRendertypeSolidShader(), GameRenderer.getRendertypeCutoutShader(),
			GameRenderer.getRendertypeCutoutMippedShader(), GameRenderer.getRendertypeTranslucentShader()
		).mapToInt(ShaderInstance::getId).forEach(program -> {
			GL20.glUseProgram(program);
			set(program, "tinymod_scale", (float) scale);
			set(program, "tinymod_gap_size", gap);
			set(program, "tinymod_haze", place == null ? 0.0F : haze);
			set(program, "tinymod_reach", before == null ? 0.0F : TravelView.reach());
			set(program, "tinymod_big_pixels", inGap && PixelShades.texture() != 0 ? 1.0F : 0.0F);
			GL20.glUniform2f(GL20.glGetUniformLocation(program, "tinymod_below"), PixelShades.x(camera.getPosition()), PixelShades.z(camera.getPosition()));
			GL20.glUniform1i(GL20.glGetUniformLocation(program, "tinymod_shades"), SHADES_UNIT);
			GL20.glUniform1i(GL20.glGetUniformLocation(program, "tinymod_place"), PLACE_UNIT);
			GL20.glUniform1i(GL20.glGetUniformLocation(program, "tinymod_before"), BEFORE_UNIT);
		});
		GL20.glUseProgram(current);
	}

	/** Draws blocks the way everyone else sees them. */
	static void setPlain(boolean plain) {
		PixelShader.plain = plain;
	}

	private static void set(int program, String name, float value) {
		GL20.glUniform1f(GL20.glGetUniformLocation(program, name), value);
	}

	private static void bind(int unit, int texture) {
		int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
		GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
		GL13.glActiveTexture(active);
	}
}
