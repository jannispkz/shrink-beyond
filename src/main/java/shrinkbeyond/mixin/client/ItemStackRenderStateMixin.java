package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.function.Consumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.TinyItemLook;

/** Draws an item smaller than it is, see TinyItemLook. */
@Mixin(ItemStackRenderState.class)
abstract class ItemStackRenderStateMixin implements TinyItemLook.Sized {
	@Unique
	private float shrinkbeyond$size = 1.0F;

	@Override
	public void shrinkbeyond$setSize(float size) {
		this.shrinkbeyond$size = size;
	}

	@Override
	public boolean shrinkbeyond$isTiny() {
		return this.shrinkbeyond$size != 1.0F;
	}

	@Inject(method = "clear", at = @At("HEAD"))
	private void shrinkbeyond$forgetSize(CallbackInfo info) {
		this.shrinkbeyond$size = 1.0F;
	}

	@Inject(method = "submit", at = @At("HEAD"))
	private void shrinkbeyond$shrink(PoseStack pose, SubmitNodeCollector drawing, int light, int overlay, int outline, CallbackInfo info) {
		pose.pushPose();
		pose.scale(this.shrinkbeyond$size, this.shrinkbeyond$size, this.shrinkbeyond$size);
	}

	@Inject(method = "submit", at = @At("RETURN"))
	private void shrinkbeyond$done(PoseStack pose, SubmitNodeCollector drawing, int light, int overlay, int outline, CallbackInfo info) {
		pose.popPose();
	}

	@ModifyVariable(method = "visitExtents", at = @At("HEAD"), argsOnly = true)
	private Consumer<Vector3fc> shrinkbeyond$shrinkExtents(Consumer<Vector3fc> output) {
		float size = this.shrinkbeyond$size;
		return size == 1.0F ? output : corner -> output.accept(corner.mul(size, new Vector3f()));
	}
}
