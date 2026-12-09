package shrinkbeyond.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.client.Giants;
import shrinkbeyond.depth.Creature;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
	/** To someone big, tiny things on the floor are no more than dust. */
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$tooSmallToSee(Entity entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> result) {
		if (entity instanceof ItemEntity item && TinyItem.isTiny(item.getItem()) && !TinySize.isTiny(Minecraft.getInstance().getCameraEntity())) {
			result.setReturnValue(false);
		}
	}

	/** The photo of the place above stays for a long time, so nothing that moves may be in it. */
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$leaveOutCreatures(Entity entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> result) {
		if (Giants.isPhotographing() && Creature.moves(entity)) {
			result.setReturnValue(false);
		}
	}
}
