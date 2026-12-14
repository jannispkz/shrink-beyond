package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelReader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.client.Giants;
import shrinkbeyond.client.LittleShadow;
import shrinkbeyond.depth.Creature;
import shrinkbeyond.giant.GiantLooks;

@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
	/** The photo of the place above stays for a long time, so nothing that moves may be in it. */
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$leaveOutCreatures(Entity entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> result) {
		if (Giants.isPhotographing() && Creature.moves(entity)) {
			result.setReturnValue(false);
		}
	}

	/** A shadow fades out a few steps away, which for a giant is many blocks. */
	@Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;distanceToSqr(DDD)D"))
	private double shrinkbeyond$keepGiantShadows(EntityRenderDispatcher dispatcher, double x, double y, double z, Entity entity,
		double atX, double atY, double atZ, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
		return GiantLooks.asIfCloser(dispatcher.distanceToSqr(x, y, z), entity);
	}

	@Inject(method = "renderShadow", at = @At("HEAD"), cancellable = true)
	private static void shrinkbeyond$fallOnLittleBlocks(PoseStack pose, MultiBufferSource buffers, Entity entity, float strength, float partialTick, LevelReader level, float radius, CallbackInfo info) {
		if (LittleShadow.draw(pose, buffers, entity, strength, partialTick, level, radius)) {
			info.cancel();
		}
	}
}
