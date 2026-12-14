package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.client.PixelShader;

/** A shader can only read what it was announced to read, and ours read more than the game's. */
@Mixin(RenderPipeline.Builder.class)
abstract class RenderPipelineMixin {
	@Shadow
	private Optional<Identifier> location;
	@Shadow
	@Final
	private Map<ShaderType, Identifier> shaders;
	@Shadow
	private Optional<Set<BindGroupLayout>> bindGroupLayouts;

	@Inject(method = "build", at = @At("HEAD"))
	private void shrinkbeyond$announce(CallbackInfoReturnable<RenderPipeline> info) {
		Identifier vertices = this.shaders.get(ShaderType.VERTEX);
		Identifier colours = this.shaders.get(ShaderType.FRAGMENT);
		if (this.location.isEmpty() || vertices == null || colours == null) {
			return;
		}
		boolean hasGlobals = this.bindGroupLayouts.isPresent() && this.bindGroupLayouts.get().stream()
			.anyMatch(group -> group.uniforms().stream().anyMatch(uniform -> uniform.name().equals("Globals")));
		PixelShader.prepare((RenderPipeline.Builder) (Object) this, this.location.get(), vertices, colours, hasGlobals);
	}
}
