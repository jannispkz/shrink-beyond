package tinymod.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tinymod.play.TinyItem;
import tinymod.size.TinySize;

/** Tiny items look like the normal ones, only smaller. */
@Mixin(ItemRenderer.class)
abstract class ItemRendererMixin {
	@Unique
	@Nullable
	private LivingEntity tinymod$holder;

	@Shadow
	public abstract void render(
		ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose, MultiBufferSource buffers, int light, int overlay, BakedModel model
	);

	@ModifyVariable(method = "getModel", at = @At("HEAD"), argsOnly = true)
	private ItemStack tinymod$useNormalModel(ItemStack stack) {
		return TinyItem.grow(stack);
	}

	@Inject(
		method = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V",
		at = @At("HEAD")
	)
	private void tinymod$rememberHolder(
		@Nullable LivingEntity holder, ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose, MultiBufferSource buffers,
		@Nullable Level level, int light, int overlay, int seed, CallbackInfo info
	) {
		this.tinymod$holder = holder;
	}

	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void tinymod$drawSmaller(
		ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose, MultiBufferSource buffers, int light, int overlay, BakedModel model, CallbackInfo info
	) {
		if (!TinyItem.isTiny(stack)) {
			return;
		}
		info.cancel();
		float size = switch (context) {
			case GUI -> 0.7F;
			case GROUND, FIXED -> 0.25F;
			// It has the right size in the hands of someone tiny.
			default -> this.tinymod$holder != null && TinySize.isTiny(this.tinymod$holder) ? 1.0F : 0.25F;
		};
		pose.pushPose();
		pose.scale(size, size, size);
		this.render(TinyItem.grow(stack), context, leftHand, pose, buffers, light, overlay, model);
		pose.popPose();
	}
}
