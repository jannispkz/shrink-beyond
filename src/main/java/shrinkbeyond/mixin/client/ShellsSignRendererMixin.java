package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.HangingSignRenderer;
import net.minecraft.client.renderer.blockentity.SignRenderer;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.PixelSign;
import shrinkbeyond.client.ShellCut;

@Mixin({SignRenderer.class, HangingSignRenderer.class})
abstract class ShellsSignRendererMixin {
	@Unique
	private static final String DRAW = "render(Lnet/minecraft/world/level/block/entity/SignBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V";

	/** The board and the text go into different buffers, so the holes are taken out of each as it is asked for. */
	@ModifyVariable(method = DRAW, at = @At("HEAD"), argsOnly = true)
	private MultiBufferSource shrinkbeyond$holes(
		MultiBufferSource buffers, SignBlockEntity sign, float partialTick, PoseStack pose, MultiBufferSource same, int light, int overlay
	) {
		// A hanging sign hands its drawing on to the normal one, which then has already begun.
		if (ShellCut.isActive()) {
			return buffers;
		}
		PixelSign.draw(sign, pose, buffers, light, overlay);
		ShellCut.begin(sign, pose);
		return ShellCut.isActive() ? type -> ShellCut.cut(buffers.getBuffer(type)) : buffers;
	}

	@Inject(method = DRAW, at = @At("RETURN"))
	private void shrinkbeyond$end(SignBlockEntity sign, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay, CallbackInfo info) {
		ShellCut.end();
		PixelSign.end();
	}
}
