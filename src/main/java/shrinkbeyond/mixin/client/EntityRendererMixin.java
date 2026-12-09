package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.client.RoomLight;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.size.TinySize;

@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin<T extends Entity> {
	/** Tiny players inside a hollow block, and their hands, would be pitch black. */
	@Inject(method = "getPackedLightCoords", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$lightInside(T entity, float partialTick, CallbackInfoReturnable<Integer> info) {
		if (TinySize.isTiny(entity)) {
			BlockPos pos = BlockPos.containing(entity.getLightProbePosition(partialTick));
			if (TinyShapes.isRoom(entity.level().getBlockState(pos))) {
				info.setReturnValue(RoomLight.at(entity.level(), pos));
			}
		}
	}
}
