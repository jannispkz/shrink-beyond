package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemFrameRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.PaintingTextureManager;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.decoration.PaintingVariant;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import shrinkbeyond.little.Hangings;
import shrinkbeyond.little.LittleFrame;
import shrinkbeyond.little.LittlePainting;
import shrinkbeyond.size.TinySize;

/** Draws little item frames and paintings. */
final class HangingRenderers {
	private static final float SCALE = (float) TinySize.TINY_SCALE;

	private HangingRenderers() {
	}

	static void register(IEventBus modBus) {
		modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
			event.registerEntityRenderer(Hangings.FRAME.get(), Frame::new);
			event.registerEntityRenderer(Hangings.PAINTING.get(), Picture::new);
		});
	}

	private static final class Frame extends ItemFrameRenderer<LittleFrame> {
		private Frame(EntityRendererProvider.Context context) {
			super(context);
		}

		/** The big one is shifted and shifted back, which would not cancel out once it is drawn small. */
		@Override
		public Vec3 getRenderOffset(LittleFrame frame, float partialTick) {
			return Vec3.ZERO;
		}

		@Override
		public void render(LittleFrame frame, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
			pose.pushPose();
			pose.scale(SCALE, SCALE, SCALE);
			frame.drawing(true);
			super.render(frame, yaw, partialTick, pose, buffers, light);
			frame.drawing(false);
			pose.popPose();
		}

		@Override
		protected int getBlockLightLevel(LittleFrame frame, BlockPos pos) {
			int light = super.getBlockLightLevel(frame, pos);
			return frame.isGlowing() ? Math.max(5, light) : light;
		}
	}

	/**
	 * The big renderer lights each square of a painting from the block it is in, which would look many blocks away from a
	 * little one. So this draws it in one piece with the light where it hangs.
	 */
	private static final class Picture extends EntityRenderer<LittlePainting> {
		private static final float FRONT = -1.0F / 32.0F;
		private static final float BACK = 1.0F / 32.0F;

		private Picture(EntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		public void render(LittlePainting painting, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
			PaintingVariant variant = painting.getVariant().value();
			PaintingTextureManager textures = Minecraft.getInstance().getPaintingTextures();
			TextureAtlasSprite picture = textures.get(variant);
			TextureAtlasSprite back = textures.getBackSprite();
			pose.pushPose();
			pose.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
			pose.scale(SCALE, SCALE, SCALE);
			VertexConsumer vertices = buffers.getBuffer(RenderType.entitySolid(this.getTextureLocation(painting)));
			PoseStack.Pose last = pose.last();
			float x = variant.width() / 2.0F;
			float y = variant.height() / 2.0F;
			quad(vertices, last, picture, light, 0, 0, -1, x, -y, FRONT, -x, -y, FRONT, -x, y, FRONT, x, y, FRONT);
			quad(vertices, last, back, light, 0, 0, 1, x, y, BACK, -x, y, BACK, -x, -y, BACK, x, -y, BACK);
			quad(vertices, last, back, light, 0, 1, 0, x, y, FRONT, -x, y, FRONT, -x, y, BACK, x, y, BACK);
			quad(vertices, last, back, light, 0, -1, 0, x, -y, BACK, -x, -y, BACK, -x, -y, FRONT, x, -y, FRONT);
			quad(vertices, last, back, light, -1, 0, 0, x, y, BACK, x, -y, BACK, x, -y, FRONT, x, y, FRONT);
			quad(vertices, last, back, light, 1, 0, 0, -x, y, FRONT, -x, -y, FRONT, -x, -y, BACK, -x, y, BACK);
			pose.popPose();
			super.render(painting, yaw, partialTick, pose, buffers, light);
		}

		/** Four corners, starting at the bottom left as it is seen, with the whole of a sprite across them. */
		private static void quad(
			VertexConsumer vertices, PoseStack.Pose pose, TextureAtlasSprite sprite, int light, int nx, int ny, int nz, float... corners
		) {
			float[] u = {0.0F, 1.0F, 1.0F, 0.0F};
			float[] v = {1.0F, 1.0F, 0.0F, 0.0F};
			for (int i = 0; i < 4; i++) {
				vertices.addVertex(pose, corners[i * 3], corners[i * 3 + 1], corners[i * 3 + 2])
					.setColor(-1)
					.setUv(sprite.getU(u[i]), sprite.getV(v[i]))
					.setOverlay(OverlayTexture.NO_OVERLAY)
					.setLight(light)
					.setNormal(pose, nx, ny, nz);
			}
		}

		@Override
		public ResourceLocation getTextureLocation(LittlePainting painting) {
			return Minecraft.getInstance().getPaintingTextures().getBackSprite().atlasLocation();
		}
	}
}
