package shrinkbeyond.client;

import net.minecraft.client.renderer.entity.TntRenderer;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.client.particle.SmokeParticle;
import net.minecraft.client.particle.Particle;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MinecartRenderer;
import net.minecraft.client.renderer.entity.SpectralArrowRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.entity.TippableArrowRenderer;
import net.minecraft.client.renderer.entity.TntMinecartRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import shrinkbeyond.little.LittleArrow;
import shrinkbeyond.little.LittleCart;
import shrinkbeyond.little.LittleThrown;
import shrinkbeyond.little.Littles;
import shrinkbeyond.size.TinySize;

/** Draws little minecarts and things in the air as the normal ones, a sixteenth the size. */
final class LittleRenderers {
	private static final float SCALE = (float) TinySize.TINY_SCALE;

	private LittleRenderers() {
	}

	static void register(IEventBus modBus) {
		modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
			event.registerEntityRenderer(Littles.CART.get(), Cart::new);
			event.registerEntityRenderer(Littles.ARROW.get(), Bolt::new);
			event.registerEntityRenderer(Littles.THROWN.get(), Thrown::new);
			event.registerEntityRenderer(Littles.TNT.get(), Tnt::new);
		});
		modBus.addListener((RegisterParticleProvidersEvent event) -> event.registerSpriteSet(Littles.SMOKE.get(), sprites -> {
			SmokeParticle.Provider big = new SmokeParticle.Provider(sprites);
			return (type, level, x, y, z, dx, dy, dz) -> {
				Particle smoke = big.createParticle(ParticleTypes.SMOKE, level, x, y, z, dx, dy, dz);
				((TinyParticles.Resizable) smoke).shrinkbeyond$resize(SCALE);
				return smoke;
			};
		}));
	}

	private static final class Thrown extends ThrownItemRenderer<LittleThrown> {
		private Thrown(EntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		public void render(LittleThrown thrown, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
			pose.pushPose();
			pose.scale(SCALE, SCALE, SCALE);
			super.render(thrown, yaw, partialTick, pose, buffers, light);
			pose.popPose();
		}
	}

	private static final class Tnt extends TntRenderer {
		private Tnt(EntityRendererProvider.Context context) {
			super(context);
			this.shadowRadius *= SCALE;
		}

		@Override
		public void render(PrimedTnt tnt, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
			pose.pushPose();
			pose.scale(SCALE, SCALE, SCALE);
			super.render(tnt, yaw, partialTick, pose, buffers, light);
			pose.popPose();
		}
	}

	private static final class Cart extends MinecartRenderer<LittleCart> {
		private final BlockRenderDispatcher blocks;

		private Cart(EntityRendererProvider.Context context) {
			super(context, ModelLayers.MINECART);
			this.blocks = context.getBlockRenderDispatcher();
			this.shadowRadius *= SCALE;
		}

		@Override
		public void render(LittleCart cart, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
			pose.pushPose();
			pose.scale(SCALE, SCALE, SCALE);
			super.render(cart, yaw, partialTick, pose, buffers, light);
			pose.popPose();
		}

		/** A lit cart of TNT swells and flashes like the big one. */
		@Override
		protected void renderMinecartContents(LittleCart cart, float partialTick, BlockState state, PoseStack pose, MultiBufferSource buffers, int light) {
			int fuse = cart.fuse();
			if (cart.kind() != LittleCart.Kind.TNT || fuse < 0) {
				super.renderMinecartContents(cart, partialTick, state, pose, buffers, light);
				return;
			}
			float left = fuse - partialTick + 1.0F;
			if (left < 10.0F) {
				float swell = Mth.clamp(1.0F - left / 10.0F, 0.0F, 1.0F);
				float size = 1.0F + swell * swell * swell * swell * 0.3F;
				pose.scale(size, size, size);
			}
			TntMinecartRenderer.renderWhiteSolidBlock(this.blocks, state, pose, buffers, light, fuse / 5 % 2 == 0);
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
			return arrow.isSpectral() ? SpectralArrowRenderer.SPECTRAL_ARROW_LOCATION
				: arrow.getColor() != -1 ? TippableArrowRenderer.TIPPED_ARROW_LOCATION : TippableArrowRenderer.NORMAL_ARROW_LOCATION;
		}
	}
}
