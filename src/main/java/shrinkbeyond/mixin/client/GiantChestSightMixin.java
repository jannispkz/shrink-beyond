package shrinkbeyond.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.giant.GiantLooks;

/** Chests, beds and the like are gone some way off, which is closer than the ground is for the eyes of the biggest giants. */
@Mixin(BlockEntityRenderDispatcher.class)
abstract class GiantChestSightMixin {
	@Redirect(
		method = "tryExtractRenderState",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderer;shouldRender(Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/phys/Vec3;)Z"
		)
	)
	private boolean shrinkbeyond$seeFromUpThere(BlockEntityRenderer<BlockEntity, ?> renderer, BlockEntity entity, Vec3 eye) {
		return renderer.shouldRender(entity, GiantLooks.nearerEye(eye, Vec3.atCenterOf(entity.getBlockPos()), Minecraft.getInstance().getCameraEntity()));
	}
}
