package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.client.TinyItemLook;
import shrinkbeyond.play.TinyItem;

/** Tiny items look like the normal ones, only smaller. */
@Mixin(ItemModelResolver.class)
abstract class ItemModelResolverMixin {
	@Shadow
	public abstract void appendItemLayers(
		ItemStackRenderState output, ItemStack stack, ItemDisplayContext context, @Nullable Level level, @Nullable ItemOwner owner, int seed
	);

	@Inject(method = "updateForTopItem", at = @At("TAIL"))
	private void shrinkbeyond$drawSmaller(
		ItemStackRenderState output, ItemStack stack, ItemDisplayContext context, @Nullable Level level, @Nullable ItemOwner owner, int seed, CallbackInfo info
	) {
		TinyItemLook.setSize(output, stack, context, owner);
	}

	@Inject(method = "appendItemLayers", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$useNormalModel(
		ItemStackRenderState output, ItemStack stack, ItemDisplayContext context, @Nullable Level level, @Nullable ItemOwner owner, int seed, CallbackInfo info
	) {
		if (!TinyItem.isTiny(stack)) {
			return;
		}
		info.cancel();
		if (!TinyItemLook.addTurf(output, stack, context)) {
			TinyItemLook.drawAs(stack, normal -> this.appendItemLayers(output, normal, context, level, owner, seed));
		}
	}

	/** It is raised and lowered like the normal one when it is changed for another. */
	@ModifyVariable(method = {"shouldPlaySwapAnimation", "swapAnimationScale"}, at = @At("HEAD"), argsOnly = true)
	private ItemStack shrinkbeyond$swapNormal(ItemStack stack) {
		return TinyItem.grow(stack);
	}
}
