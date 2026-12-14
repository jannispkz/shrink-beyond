package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.GiantClient;
import shrinkbeyond.client.SkyFog;

/**
 * To the biggest giants the land fades into blue haze, below a sky that is black. The game has one fog for both, so the
 * sky gets a second one.
 */
@Mixin(FogRenderer.class)
abstract class FogRendererMixin implements SkyFog {
	@Unique
	@Nullable
	private MappableRingBuffer shrinkbeyond$sky;
	@Unique
	private boolean shrinkbeyond$apart;

	@Inject(method = "updateBuffer(Lnet/minecraft/client/renderer/fog/FogData;)V", at = @At("HEAD"))
	private void shrinkbeyond$keepForSky(FogData fog, CallbackInfo info) {
		this.shrinkbeyond$apart = GiantClient.space() > 0.0F;
		if (!this.shrinkbeyond$apart) {
			return;
		}
		if (this.shrinkbeyond$sky == null) {
			this.shrinkbeyond$sky = new MappableRingBuffer(() -> "Sky fog UBO", 130, FogRenderer.FOG_UBO_SIZE);
		}
		try (GpuBufferSlice.MappedView view = this.shrinkbeyond$sky.currentBuffer().map(false, true)) {
			Std140Builder.intoBuffer(view.data())
				.putVec4(fog.color)
				.putFloat(fog.environmentalStart)
				.putFloat(fog.environmentalEnd)
				.putFloat(fog.renderDistanceStart)
				.putFloat(fog.renderDistanceEnd)
				.putFloat(fog.skyEnd)
				.putFloat(fog.cloudEnd);
		}
	}

	@ModifyArg(
		method = "updateBuffer(Lnet/minecraft/client/renderer/fog/FogData;)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/fog/FogRenderer;updateBuffer(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V")
	)
	private Vector4f shrinkbeyond$hazeOverLand(Vector4f sky) {
		return this.shrinkbeyond$apart ? GiantClient.haze(sky) : sky;
	}

	@Inject(method = "endFrame", at = @At("RETURN"))
	private void shrinkbeyond$next(CallbackInfo info) {
		if (this.shrinkbeyond$apart) {
			this.shrinkbeyond$sky.rotate();
		}
	}

	@Inject(method = "close", at = @At("RETURN"))
	private void shrinkbeyond$close(CallbackInfo info) {
		if (this.shrinkbeyond$sky != null) {
			this.shrinkbeyond$sky.close();
		}
	}

	@Override
	@Nullable
	public GpuBufferSlice shrinkbeyond$skyFog() {
		return this.shrinkbeyond$apart ? this.shrinkbeyond$sky.currentBuffer().slice(0L, FogRenderer.FOG_UBO_SIZE) : null;
	}
}
