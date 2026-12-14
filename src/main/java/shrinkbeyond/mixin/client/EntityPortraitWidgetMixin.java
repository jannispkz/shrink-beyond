package shrinkbeyond.mixin.client;

import net.minecraft.client.gui.screens.social.EntityPortraitWidget;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.giant.GiantSize;

@Mixin(EntityPortraitWidget.class)
abstract class EntityPortraitWidgetMixin {
	/** The biggest giants are far taller than the part of them the game centres the picture by. */
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;", at = @At("RETURN"))
	private static void shrinkbeyond$centreGiants(Entity entity, CallbackInfoReturnable<EntityRenderState> info) {
		if (GiantSize.isColossal(entity) && info.getReturnValue() instanceof LivingEntityRenderState picture) {
			picture.boundingBoxHeight *= (float) (GiantSize.height(entity) / entity.getBbHeight());
		}
	}
}
