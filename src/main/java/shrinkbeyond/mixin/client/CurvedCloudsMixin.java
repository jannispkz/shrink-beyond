package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.client.CurvedClouds;
import shrinkbeyond.client.GiantClient;
import shrinkbeyond.client.WorldBend;

@Mixin(LevelRenderer.class)
abstract class CurvedCloudsMixin {
	@Shadow
	private boolean generateClouds;
	@Shadow
	private CloudStatus prevCloudsType;

	@Unique
	private boolean shrinkbeyond$curved;
	@Unique
	private float shrinkbeyond$fogStart;
	@Unique
	private float shrinkbeyond$fogEnd;

	@Inject(method = "renderClouds", at = @At("HEAD"))
	private void shrinkbeyond$buildAgain(CallbackInfo info) {
		if (this.shrinkbeyond$curved != WorldBend.isCurved()) {
			this.shrinkbeyond$curved = WorldBend.isCurved();
			this.generateClouds = true;
		}
	}

	@Inject(method = "buildClouds", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$buildInPieces(Tesselator tesselator, double x, double y, double z, Vec3 colour, CallbackInfoReturnable<MeshData> info) {
		if (this.shrinkbeyond$curved) {
			info.setReturnValue(CurvedClouds.build(tesselator, x, y, z, colour, this.prevCloudsType == CloudStatus.FANCY));
		}
	}

	/** Around the world of the biggest the clouds thin out by themselves, and the haze of the land is not for them. */
	@Inject(method = "renderClouds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/FogRenderer;levelFogColor()V"))
	private void shrinkbeyond$clearAir(CallbackInfo info) {
		this.shrinkbeyond$fogStart = RenderSystem.getShaderFogStart();
		this.shrinkbeyond$fogEnd = RenderSystem.getShaderFogEnd();
		if (this.shrinkbeyond$curved && GiantClient.space() > 0.0F) {
			RenderSystem.setShaderFogStart(10000.0F);
			RenderSystem.setShaderFogEnd(20000.0F);
		}
	}

	@Inject(method = "renderClouds", at = @At("TAIL"))
	private void shrinkbeyond$airAsBefore(CallbackInfo info) {
		if (this.shrinkbeyond$curved && this.shrinkbeyond$fogEnd > 0.0F) {
			RenderSystem.setShaderFogStart(this.shrinkbeyond$fogStart);
			RenderSystem.setShaderFogEnd(this.shrinkbeyond$fogEnd);
		}
	}
}
