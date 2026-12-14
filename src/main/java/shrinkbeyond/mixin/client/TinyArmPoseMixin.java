package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.play.TinyItem;

@Mixin(AvatarRenderer.class)
abstract class TinyArmPoseMixin {
	/** Others see a loaded tiny crossbow held up like any other. */
	@ModifyVariable(
		method = "getArmPose(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/InteractionHand;)"
			+ "Lnet/minecraft/client/model/HumanoidModel$ArmPose;",
		at = @At("HEAD"), argsOnly = true
	)
	private static ItemStack shrinkbeyond$aimIt(ItemStack held) {
		return TinyItem.grow(held);
	}

	/** And a tiny spyglass is put to the eye. */
	@Redirect(
		method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;is(Ljava/lang/Object;)Z")
	)
	private boolean shrinkbeyond$toTheEye(ItemStack stack, Object item) {
		return TinyItem.grow(stack).getItem() == item;
	}
}
