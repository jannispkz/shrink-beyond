package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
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
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.client.TurfModels;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** Tiny items look like the normal ones, only smaller. */
@Mixin(ItemRenderer.class)
abstract class ItemRendererMixin {
	@Unique
	@Nullable
	private LivingEntity shrinkbeyond$holder;

	@Unique
	@Nullable
	private BakedModel shrinkbeyond$turf;

	@Shadow
	public abstract void render(
		ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose, MultiBufferSource buffers, int light, int overlay, BakedModel model
	);

	@ModifyVariable(method = "getModel", at = @At("HEAD"), argsOnly = true)
	private ItemStack shrinkbeyond$useNormalModel(ItemStack stack) {
		// Remembered here, because afterwards nothing tells that it was tiny.
		this.shrinkbeyond$turf = TinyItem.isTiny(stack) ? TurfModels.of(TinyItem.blockOf(stack)) : null;
		return TinyItem.grow(stack);
	}

	@Inject(method = "getModel", at = @At("RETURN"), cancellable = true)
	private void shrinkbeyond$useTurfModel(CallbackInfoReturnable<BakedModel> info) {
		if (this.shrinkbeyond$turf != null) {
			info.setReturnValue(this.shrinkbeyond$turf);
		}
	}

	@Inject(
		method = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V",
		at = @At("HEAD")
	)
	private void shrinkbeyond$rememberHolder(
		@Nullable LivingEntity holder, ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose, MultiBufferSource buffers,
		@Nullable Level level, int light, int overlay, int seed, CallbackInfo info
	) {
		this.shrinkbeyond$holder = holder;
	}

	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$drawSmaller(
		ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose, MultiBufferSource buffers, int light, int overlay, BakedModel model, CallbackInfo info
	) {
		if (!TinyItem.isTiny(stack)) {
			return;
		}
		info.cancel();
		float size = switch (context) {
			// Only someone big needs to be shown that these are not normal items.
			case GUI -> Minecraft.getInstance().player != null && TinySize.usesTinyThings(Minecraft.getInstance().player) ? 1.0F : 0.7F;
			// What lies on the floor is made small as a whole, see ItemEntityRendererMixin.
			case GROUND -> 1.0F;
			case FIXED -> 0.25F;
			// It has the right size in the hands of someone tiny.
			default -> this.shrinkbeyond$holder != null && TinySize.usesTinyThings(this.shrinkbeyond$holder) ? 1.0F : 0.25F;
		};
		pose.pushPose();
		pose.scale(size, size, size);
		this.render(TinyItem.grow(stack), context, leftHand, pose, buffers, light, overlay, model);
		pose.popPose();
	}
}
