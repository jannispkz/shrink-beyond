package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import shrinkbeyond.play.DugBlock;

/** Chests and pots are drawn by code of their own, which has to be asked for the block that was picked up. */
public final class DugIcons implements IClientItemExtensions {
	private BlockEntityWithoutLevelRenderer renderer;

	@Override
	public BlockEntityWithoutLevelRenderer getCustomRenderer() {
		if (this.renderer == null) {
			Minecraft client = Minecraft.getInstance();
			this.renderer = new BlockEntityWithoutLevelRenderer(client.getBlockEntityRenderDispatcher(), client.getEntityModels()) {
				@Override
				public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
					DugBlock.Contents contents = DugBlock.contents(stack);
					if (contents != null) {
						ItemStack itself = new ItemStack(contents.block().getBlock());
						IClientItemExtensions.of(itself).getCustomRenderer().renderByItem(itself, context, pose, buffers, light, overlay);
					}
				}
			};
		}
		return this.renderer;
	}
}
