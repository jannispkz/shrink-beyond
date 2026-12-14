package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemFrameRenderer;
import net.minecraft.client.renderer.entity.state.ItemFrameRenderState;
import net.minecraft.client.renderer.entity.state.PaintingRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.decoration.painting.PaintingVariant;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.little.Hangings;
import shrinkbeyond.little.LittleFrame;
import shrinkbeyond.little.LittlePainting;
import shrinkbeyond.size.TinySize;

/** Draws little item frames and paintings. */
final class HangingRenderers {
	private static final float SCALE = (float) TinySize.TINY_SCALE;

	private HangingRenderers() {
	}

	static void register() {
		ClientObjects.entity(Hangings.FRAME, Frame::new);
		ClientObjects.entity(Hangings.PAINTING, Picture::new);
	}

	private static final class Frame extends ItemFrameRenderer<LittleFrame> {
		private final BlockModelResolver blocks;

		private Frame(EntityRendererProvider.Context context) {
			super(context);
			this.blocks = context.getBlockModelResolver();
		}

		/** The big one is shifted and shifted back, which would not cancel out once it is drawn small. */
		@Override
		public Vec3 getRenderOffset(ItemFrameRenderState state) {
			return Vec3.ZERO;
		}

		@Override
		public void extractRenderState(LittleFrame frame, ItemFrameRenderState state, float partialTick) {
			super.extractRenderState(frame, state, partialTick);
			// The game tells a glowing one by what kind of entity it is, but here both are the same.
			state.isGlowFrame = frame.isGlowing();
			if (state.isGlowFrame && !state.isInvisible) {
				this.blocks.updateForItemFrame(state.frameModel, true, state.mapId != null);
			}
		}

		@Override
		public void submit(ItemFrameRenderState state, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera) {
			pose.pushPose();
			pose.scale(SCALE, SCALE, SCALE);
			super.submit(state, pose, drawing, camera);
			pose.popPose();
		}

		@Override
		protected int getBlockLightLevel(LittleFrame frame, BlockPos pos) {
			int light = super.getBlockLightLevel(frame, pos);
			return frame.isGlowing() ? Math.max(GLOW_FRAME_BRIGHTNESS, light) : light;
		}
	}

	/**
	 * The big renderer lights each square of a painting from the block it is in, which would look many blocks away from a
	 * little one. So this draws it in one piece with the light where it hangs.
	 */
	private static final class Picture extends EntityRenderer<LittlePainting, PaintingRenderState> {
		private static final Identifier BACK_SIDE = Identifier.withDefaultNamespace("back");
		private static final float FRONT = -1.0F / 32.0F;
		private static final float BACK = 1.0F / 32.0F;

		private final TextureAtlas pictures;

		private Picture(EntityRendererProvider.Context context) {
			super(context);
			this.pictures = context.getAtlas(AtlasIds.PAINTINGS);
		}

		@Override
		public PaintingRenderState createRenderState() {
			return new PaintingRenderState();
		}

		@Override
		public void extractRenderState(LittlePainting painting, PaintingRenderState state, float partialTick) {
			super.extractRenderState(painting, state, partialTick);
			state.direction = painting.getDirection();
			state.variant = painting.getVariant().value();
		}

		@Override
		public void submit(PaintingRenderState state, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera) {
			PaintingVariant variant = state.variant;
			if (variant == null) {
				return;
			}
			TextureAtlasSprite picture = this.pictures.getSprite(variant.assetId());
			TextureAtlasSprite back = this.pictures.getSprite(BACK_SIDE);
			int light = state.lightCoords;
			pose.pushPose();
			pose.rotateDegrees(Axis.YP, 180.0F - state.direction.toYRot());
			pose.scale(SCALE, SCALE, SCALE);
			drawing.submitCustomGeometry(pose, RenderTypes.entitySolidZOffsetForward(back.atlasLocation()), (last, vertices) -> {
				float x = variant.width() / 2.0F;
				float y = variant.height() / 2.0F;
				quad(vertices, last, picture, light, 0, 0, -1, x, -y, FRONT, -x, -y, FRONT, -x, y, FRONT, x, y, FRONT);
				quad(vertices, last, back, light, 0, 0, 1, x, y, BACK, -x, y, BACK, -x, -y, BACK, x, -y, BACK);
				quad(vertices, last, back, light, 0, 1, 0, x, y, FRONT, -x, y, FRONT, -x, y, BACK, x, y, BACK);
				quad(vertices, last, back, light, 0, -1, 0, x, -y, BACK, -x, -y, BACK, -x, -y, FRONT, x, -y, FRONT);
				quad(vertices, last, back, light, -1, 0, 0, x, y, BACK, x, -y, BACK, x, -y, FRONT, x, y, FRONT);
				quad(vertices, last, back, light, 1, 0, 0, -x, y, FRONT, -x, -y, FRONT, -x, -y, BACK, -x, y, BACK);
			});
			pose.popPose();
			super.submit(state, pose, drawing, camera);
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
	}
}
