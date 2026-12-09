package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.DecoratedPotRenderer;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.ShellCut;

@Mixin(DecoratedPotRenderer.class)
abstract class ShellsPotRendererMixin {
	@Unique
	private static final String DRAW = "render(Lnet/minecraft/world/level/block/entity/DecoratedPotBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V";

	/** The pot draws into several buffers, so the holes are taken out of each as it asks for it. */
	@ModifyVariable(method = DRAW, at = @At("HEAD"), argsOnly = true)
	private MultiBufferSource shrinkbeyond$holes(MultiBufferSource buffers, DecoratedPotBlockEntity entity, float partialTick, PoseStack pose) {
		ShellCut.begin(entity, pose);
		return ShellCut.isActive() ? type -> ShellCut.cut(buffers.getBuffer(type)) : buffers;
	}

	@Inject(method = DRAW, at = @At("RETURN"))
	private void shrinkbeyond$end(DecoratedPotBlockEntity entity, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay, CallbackInfo info) {
		ShellCut.end();
	}
}
