package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MinecartRenderer;
import net.minecraft.client.renderer.entity.TippableArrowRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import shrinkbeyond.little.LittleArrow;
import shrinkbeyond.little.LittleCart;
import shrinkbeyond.little.Littles;
import shrinkbeyond.size.TinySize;

/** Draws little minecarts and arrows as the normal ones, a sixteenth the size. */
final class LittleRenderers {
	private static final float SCALE = (float) TinySize.TINY_SCALE;

	private LittleRenderers() {
	}

	static void register(IEventBus modBus) {
		modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
			event.registerEntityRenderer(Littles.CART.get(), Cart::new);
			event.registerEntityRenderer(Littles.ARROW.get(), Bolt::new);
		});
	}

	private static final class Cart extends MinecartRenderer<LittleCart> {
		private Cart(EntityRendererProvider.Context context) {
			super(context, ModelLayers.MINECART);
			this.shadowRadius *= SCALE;
		}

		@Override
		public void render(LittleCart cart, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
			pose.pushPose();
			pose.scale(SCALE, SCALE, SCALE);
			super.render(cart, yaw, partialTick, pose, buffers, light);
			pose.popPose();
		}
	}

	private static final class Bolt extends ArrowRenderer<LittleArrow> {
		private Bolt(EntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		public void render(LittleArrow arrow, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
			pose.pushPose();
			pose.scale(SCALE, SCALE, SCALE);
			super.render(arrow, yaw, partialTick, pose, buffers, light);
			pose.popPose();
		}

		@Override
		public ResourceLocation getTextureLocation(LittleArrow arrow) {
			return TippableArrowRenderer.NORMAL_ARROW_LOCATION;
		}
	}
}
