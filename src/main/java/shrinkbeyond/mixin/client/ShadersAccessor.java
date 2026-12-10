package shrinkbeyond.mixin.client;

import java.util.Map;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameRenderer.class)
public interface ShadersAccessor {
	@Accessor("shaders")
	Map<String, ShaderInstance> shrinkbeyond$getShaders();
}
