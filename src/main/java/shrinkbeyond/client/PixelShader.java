package shrinkbeyond.client;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.GlobalSettingsUniform;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.system.MemoryStack;
import shrinkbeyond.size.TinySize;

/** Adds fine details to the shader that draws blocks, because players get very close to them. */
public final class PixelShader {
	private static final String MAIN = "void main()";
	/** The game's shaders for blocks are one file for each half, and so are the parts that get added to them. */
	private static final String VERTICES = "shaders/core/terrain.vsh";
	private static final String COLOURS = "shaders/core/terrain.fsh";
	private static final String POSITION = "vec3 pos = vertexData.position + (ChunkPosition - CameraBlockPos) + CameraOffset;";
	private static final String LOOKUP = "(UseRgss == 1 ? sampleRGSS(Sampler0, texCoord0, 1.0f / TextureSize) : sampleNearest(Sampler0, texCoord0, 1.0f / TextureSize))";
	/** Where the colour is done, apart from being mixed with what is behind it. */
	private static final String DONE = "#ifdef OIT_ACCUMULATE\n    color = sampleColorForAccumulation(color);";
	/** What comes right after everything the shader reads. */
	private static final String FIRST = "const float ENVIRONMENTAL_BACKGROUND_BLEND_START";
	private static final String GLOBALS = "int UseRgss;\n";

	private static final float GAP = 1.0F / 72.0F;
	/** As wide as the real gaps that players can fall into. */
	private static final float WIDE_GAP = 1.0F / 16.0F;
	/** What numbers.glsl takes, in bytes, behind the game's own numbers. */
	public static final int NUMBERS = 48;

	/** The pictures that pixels.glsl looks at. */
	private static final BindGroupLayout PICTURES = BindGroupLayout.builder()
		.withUniform("shrinkbeyond_place", UniformType.COMBINED_IMAGE_SAMPLER)
		.withUniform("shrinkbeyond_before", UniformType.COMBINED_IMAGE_SAMPLER)
		.withUniform("shrinkbeyond_shades", UniformType.COMBINED_IMAGE_SAMPLER)
		.build();

	private static boolean plain;
	/** Whether both halves are the way they have to be. When another mod replaced one, the other has to stay as it is. */
	private static volatile boolean possible;

	private PixelShader() {
	}

	/** Called before the game reads its shaders. */
	public static void look(ResourceManager files) {
		String vertices = read(files, VERTICES);
		String colours = read(files, COLOURS);
		possible = vertices.contains(MAIN) && vertices.contains(POSITION)
			&& colours.contains(FIRST) && colours.contains(LOOKUP) && colours.contains(DONE) && read(files, "shaders/include/globals.glsl").contains(GLOBALS);
	}

	private static String read(ResourceManager files, String path) {
		Optional<Resource> file = files.getResource(Identifier.withDefaultNamespace(path));
		try {
			return file.isEmpty() ? "" : file.get().readAllAsString();
		} catch (IOException exception) {
			return "";
		}
	}

	/** Called with every shader before the game builds it. */
	public static String patch(Identifier file, String source) {
		if (!file.getNamespace().equals(Identifier.DEFAULT_NAMESPACE)) {
			return source;
		}
		if (possible && file.getPath().equals(VERTICES)) {
			source = patchVertices(source);
		} else if (possible && file.getPath().equals(COLOURS)) {
			return patchColours(source);
		}
		return WorldBend.patch(file.getPath(), source);
	}

	/** Gives every shader our numbers along with the ones the game hands to all of them. */
	public static String patchInclude(Identifier file, String source) {
		return file.equals(Identifier.withDefaultNamespace("globals.glsl")) ? source.replace(GLOBALS, GLOBALS + read("numbers")) : source;
	}

	private static String patchColours(String source) {
		return source
			.replace(LOOKUP, "shrinkbeyond_pixels(" + LOOKUP + ", Sampler0, texCoord0)")
			.replace("FogColor.rgb", "shrinkbeyond_fog(FogColor.rgb)")
			.replace(DONE, "color = shrinkbeyond_arrive(color);\n    " + DONE)
			.replace(FIRST, read("pixels") + "\n" + FIRST);
	}

	/** Passes on where in the world each point is, which the other half of the shader needs to know. */
	private static String patchVertices(String source) {
		return source
			.replace(MAIN, "layout(location = 5) out vec3 shrinkbeyond_position;\nlayout(location = 6) out vec3 shrinkbeyond_pixel;\n\n" + MAIN)
			.replace(POSITION, POSITION + "\n    shrinkbeyond_position = pos;\n    shrinkbeyond_pixel = vertexData.position * 16.0;");
	}

	private static String read(String name) {
		try (InputStream file = PixelShader.class.getResourceAsStream("/assets/shrinkbeyond/shaders/" + name + ".glsl")) {
			return new String(file.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException exception) {
			throw new UncheckedIOException(exception);
		}
	}

	/** Called with every combination of shaders and settings before the game builds it. */
	public static void prepare(RenderPipeline.Builder builder, Identifier name, Identifier vertices, Identifier colours, boolean hasGlobals) {
		if (!hasGlobals && WorldBend.isWorldShader("shaders/" + vertices.getPath() + ".vsh") && vertices.getNamespace().equals(Identifier.DEFAULT_NAMESPACE)) {
			builder.withBindGroupLayout(BindGroupLayouts.GLOBALS);
		}
		if (colours.equals(Identifier.withDefaultNamespace("core/terrain"))) {
			builder.withBindGroupLayout(PICTURES);
			if (!name.getPath().contains("translucent")) {
				builder.withShaderDefine("SHRINKBEYOND_GAPS");
			}
		}
	}

	/** Called before the world is drawn. */
	public static void begin(Camera camera, float partialTick) {
		WorldBend.begin(camera, partialTick);
		Panorama before = TravelView.before();
		Panorama place = OldPlace.pictures();
		boolean inGap = DepthEffects.isInGap();
		Vec3 middle = WorldBend.middle(camera.position());
		write(numbers -> numbers
			.putFloat(plain ? 1.0F : (float) TinySize.scaleOf(camera.entity()))
			.putFloat(Mth.lerp(Math.max(HipKeys.gapWidth(), TravelView.gapWidth()), GAP, WIDE_GAP))
			.putFloat(place == null ? 0.0F : DepthEffects.haze(camera))
			.putFloat(before == null ? 0.0F : TravelView.reach())
			.putFloat(inGap && PixelShades.picture() != null ? 1.0F : 0.0F)
			.putFloat((float) WorldBend.curve())
			.putVec2(PixelShades.x(camera.position()), PixelShades.z(camera.position()))
			.putVec3((float) middle.x, (float) middle.y, (float) middle.z));
		aim(camera.position());
	}

	/** Called when the world is done, because the same shaders also draw the hand and the screens. */
	public static void end() {
		write(numbers -> {
			for (int i = 0; i < NUMBERS / Float.BYTES; i++) {
				numbers.putFloat(0.0F);
			}
		});
	}

	private static void write(Consumer<Std140Builder> numbers) {
		write(GlobalSettingsUniform.UBO_SIZE, NUMBERS, numbers);
	}

	/** Changes some of the numbers that the game hands to all shaders. */
	private static void write(int from, int size, Consumer<Std140Builder> numbers) {
		GpuBuffer buffer = RenderSystem.getGlobalSettingsUniform();
		if (buffer == null || buffer.size() < GlobalSettingsUniform.UBO_SIZE + NUMBERS) {
			return;
		}
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		try (MemoryStack stack = MemoryStack.stackPush()) {
			Std140Builder builder = Std140Builder.onStack(stack, size);
			numbers.accept(builder);
			encoder.writeToBuffer(buffer.slice(from, size), builder.get());
		}
	}

	/** The game only says once a frame where the camera is, but a photo is taken in between. */
	private static void aim(Vec3 camera) {
		if (Panorama.isPhotographing()) {
			int x = Mth.floor(camera.x);
			int y = Mth.floor(camera.y);
			int z = Mth.floor(camera.z);
			write(0, 12, numbers -> numbers.putIVec3(x, y, z));
			write(16, 12, numbers -> numbers.putVec3((float) (x - camera.x), (float) (y - camera.y), (float) (z - camera.z)));
		}
	}

	/** Called before blocks are drawn into the open picture. */
	public static void givePictures(RenderPass pass, GpuTextureView atlas) {
		GpuSampler smooth = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
		Panorama place = OldPlace.pictures();
		Panorama before = TravelView.before();
		TextureHandle shades = PixelShades.picture();
		// There always has to be one, even when the shader is not going to look at it.
		pass.setUniform("shrinkbeyond_place", place == null ? atlas : place.texture(), smooth);
		pass.setUniform("shrinkbeyond_before", before == null ? atlas : before.texture(), smooth);
		pass.setUniform("shrinkbeyond_shades", shades == null ? atlas : shades.textureView(), RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST));
	}

	/** Draws blocks the way everyone else sees them. */
	static void setPlain(boolean plain) {
		PixelShader.plain = plain;
	}
}
