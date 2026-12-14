package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.AbstractSignRenderer;
import net.minecraft.client.renderer.blockentity.state.SignRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.ShellCut;

/** Where there is no board any more, there are no letters either. */
@Mixin(AbstractSignRenderer.class)
abstract class ShellsSignRendererMixin {
	private static final String DRAW = "submit(Lnet/minecraft/client/renderer/blockentity/state/SignRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V";

	@Shadow
	@Final
	private Font font;

	@Inject(method = DRAW, at = @At("HEAD"))
	private void shrinkbeyond$begin(SignRenderState state, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera, CallbackInfo info) {
		ShellCut.begin(state, pose);
	}

	@Inject(method = DRAW, at = @At("RETURN"))
	private void shrinkbeyond$end(SignRenderState state, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera, CallbackInfo info) {
		ShellCut.end();
	}

	@Redirect(
		method = "submitSignText",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitText(Lcom/mojang/blaze3d/vertex/PoseStack;FFLnet/minecraft/util/FormattedCharSequence;ZLnet/minecraft/client/gui/Font$DisplayMode;IIII)V"
		)
	)
	private void shrinkbeyond$holes(
		SubmitNodeCollector drawing, PoseStack pose, float x, float y, FormattedCharSequence line, boolean shadow, Font.DisplayMode mode, int light, int color,
		int background, int outline
	) {
		ShellCut.write(this.font, line, x, y, pose, (letters, at) -> drawing.submitText(pose, at, y, letters, shadow, mode, light, color, background, outline));
	}
}
