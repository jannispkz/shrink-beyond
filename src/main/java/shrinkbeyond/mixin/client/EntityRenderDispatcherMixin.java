package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelReader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.client.Giants;
import shrinkbeyond.depth.Creature;

@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
	/** The photo of the place above stays for a long time, so nothing that moves may be in it. */
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$leaveOutCreatures(
		Entity entity, Frustum frustum, double x, double y, double z, float partialTick, CallbackInfoReturnable<Boolean> result
	) {
		if (Giants.isPhotographing() && Creature.moves(entity)) {
			result.setReturnValue(false);
		}
	}
}
