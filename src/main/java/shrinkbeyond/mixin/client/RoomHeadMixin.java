package shrinkbeyond.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.client.HollowHeads;

/** Only heads standing in the world get eye holes, not ones that are held or worn. */
@Mixin(SkullBlockRenderer.class)
abstract class RoomHeadMixin {
	@Redirect(
		method = "render(Lnet/minecraft/world/level/block/entity/SkullBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/blockentity/SkullBlockRenderer;getRenderType(Lnet/minecraft/world/level/block/SkullBlock$Type;Lnet/minecraft/world/item/component/ResolvableProfile;)Lnet/minecraft/client/renderer/RenderType;"
		)
	)
	private RenderType shrinkbeyond$openEyes(
		SkullBlock.Type type, ResolvableProfile profile,
		SkullBlockEntity head, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay
	) {
		RenderType hollow = HollowHeads.of(head.getBlockState());
		return hollow != null ? hollow : SkullBlockRenderer.getRenderType(type, profile);
	}
}
