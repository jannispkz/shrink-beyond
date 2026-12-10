package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.preprocessor.GlslPreprocessor;
import com.mojang.blaze3d.shaders.Program;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.util.HashSet;
import java.util.Set;
import org.apache.commons.io.IOUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.client.PixelShader;
import shrinkbeyond.client.WorldBend;

@Mixin(Program.class)
abstract class ProgramMixin {
	@Unique
	private static final Set<String> SHRINKBEYOND_BLOCK_SHADERS = Set.of(
		"rendertype_solid", "rendertype_cutout", "rendertype_cutout_mipped", "rendertype_translucent"
	);
	@Unique
	private static final Set<String> SHRINKBEYOND_PATCHED = new HashSet<>();

	@Redirect(
		method = "compileShaderInternal",
		at = @At(value = "INVOKE", target = "Lorg/apache/commons/io/IOUtils;toString(Ljava/io/InputStream;Ljava/nio/charset/Charset;)Ljava/lang/String;")
	)
	private static String shrinkbeyond$addDetails(
		InputStream file, Charset charset, Program.Type type, String name, InputStream sameFile, String pack, GlslPreprocessor preprocessor
	) throws IOException {
		String source = IOUtils.toString(file, charset);
		String shader = name.replace("minecraft:", "");
		if (!SHRINKBEYOND_BLOCK_SHADERS.contains(shader)) {
			return type == Program.Type.VERTEX ? WorldBend.patch(shader, source) : source;
		}
		// The vertex half always comes first. When another mod replaced it, the other half has to stay the way it is.
		if (type == Program.Type.VERTEX) {
			boolean possible = PixelShader.canPatchVertices(source);
			if (possible) {
				SHRINKBEYOND_PATCHED.add(shader);
			} else {
				SHRINKBEYOND_PATCHED.remove(shader);
			}
			return WorldBend.patch(shader, possible ? PixelShader.patchVertices(source) : source);
		}
		return SHRINKBEYOND_PATCHED.contains(shader)
			? PixelShader.patch(source, "texture(Sampler0, texCoord0)", "Sampler0", "texCoord0", !shader.equals("rendertype_translucent"))
			: source;
	}
}
