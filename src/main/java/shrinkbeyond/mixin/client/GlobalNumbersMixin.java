package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import java.nio.ByteBuffer;
import net.minecraft.client.renderer.GlobalSettingsUniform;
import org.lwjgl.system.MemoryStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.PixelShader;

/** Makes room for our own numbers behind the ones that the game hands to all of its shaders. */
@Mixin(GlobalSettingsUniform.class)
abstract class GlobalNumbersMixin {
	@Shadow
	@Final
	private GpuBuffer buffer;

	@ModifyArg(
		method = "<init>",
		at = @At(
			value = "INVOKE",
			target = "Lcom/mojang/renderpearl/api/device/GpuDevice;createBuffer(Ljava/util/function/Supplier;IJ)Lcom/mojang/renderpearl/api/buffers/GpuBuffer;"
		),
		index = 2
	)
	private long shrinkbeyond$makeRoom(long size) {
		return size + PixelShader.NUMBERS;
	}

	@Inject(method = "<init>", at = @At("RETURN"))
	private void shrinkbeyond$startEmpty(CallbackInfo info) {
		try (MemoryStack stack = MemoryStack.stackPush()) {
			ByteBuffer nothing = stack.calloc(PixelShader.NUMBERS);
			RenderSystem.getDevice().createCommandEncoder().writeToBuffer(this.buffer.slice(GlobalSettingsUniform.UBO_SIZE, PixelShader.NUMBERS), nothing);
		}
	}
}
