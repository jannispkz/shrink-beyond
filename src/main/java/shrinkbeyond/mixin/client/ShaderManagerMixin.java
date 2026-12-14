package shrinkbeyond.mixin.client;

import com.google.common.collect.ImmutableMap;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import java.io.IOException;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.client.PixelShader;

@Mixin(ShaderManager.class)
abstract class ShaderManagerMixin {
	@Inject(method = "loadConfigs", at = @At("HEAD"))
	private static void shrinkbeyond$lookAtShaders(ResourceManager files, CallbackInfoReturnable<ShaderManager.Configs> info) {
		PixelShader.look(files);
	}

	@Redirect(method = "loadShader", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/packs/resources/Resource;readAllAsString()Ljava/lang/String;"))
	private static String shrinkbeyond$addDetails(
		Resource resource, Identifier file, Resource sameResource, ShaderType type, ImmutableMap.Builder<?, String> output
	) throws IOException {
		return PixelShader.patch(file, resource.readAllAsString());
	}

	@ModifyArg(
		method = "loadInclude",
		at = @At(
			value = "INVOKE",
			target = "Lcom/mojang/blaze3d/pipeline/ShaderSource$CachedIncludeSource;create(Lnet/minecraft/resources/Identifier;Ljava/lang/String;)Lcom/mojang/blaze3d/pipeline/ShaderSource$CachedIncludeSource;"
		),
		index = 1
	)
	private static String shrinkbeyond$addNumbers(Identifier file, String source) {
		return PixelShader.patchInclude(file, source);
	}
}
