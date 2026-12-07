package shrinkbeyond.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.util.function.ObjIntConsumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL30;

/** Pictures of everything around the player in all six directions, next to each other in one texture. */
final class Panorama {
	/** Yaw and pitch. The shader for blocks expects the same order. */
	private static final float[][] DIRECTIONS = {{0, 0}, {90, 0}, {180, 0}, {270, 0}, {0, -90}, {0, 90}};
	private static final int SIDES = 4;
	private static final int COLUMNS = 3;
	private static final int ROWS = 2;
	private static final float RADIUS = 60.0F;
	private static final int GROUND = 32;

	private final RenderTarget pictures;
	private final int size;

	private Panorama(int size) {
		this.size = size;
		this.pictures = new TextureTarget(size * COLUMNS, size * ROWS, false, Minecraft.ON_OSX);
		this.pictures.setFilterMode(GL30.GL_LINEAR);
	}

	static Panorama take(Minecraft client) {
		// As sharp as what is on the screen right now.
		Panorama panorama = new Panorama(Mth.clamp(client.getWindow().getHeight() * 3 / 2, 512, 2048));
		photograph(client, panorama.size, DIRECTIONS, panorama::add);
		panorama.makeSolid();
		return panorama;
	}

	/** The colour of the ground right below the player, without all the details that only players this small can see. */
	static Vec3 ground(Minecraft client) {
		Vec3[] colour = new Vec3[1];
		PixelShader.setPlain(true);
		try {
			photograph(client, GROUND, new float[][] {{0, 90}}, (room, index) -> {
				GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, room.frameBufferId);
				colour[0] = average(GROUND / 2 - 1, GROUND / 2 - 1, 2, 2);
			});
		} finally {
			PixelShader.setPlain(false);
		}
		return colour[0];
	}

	private static void photograph(Minecraft client, int size, float[][] directions, ObjIntConsumer<RenderTarget> develop) {
		LocalPlayer player = client.player;
		Window window = client.getWindow();
		int width = window.getWidth();
		int height = window.getHeight();
		float yaw = player.getYRot();
		float oldYaw = player.yRotO;
		float pitch = player.getXRot();
		float oldPitch = player.xRotO;
		float bob = player.bob;
		float oldBob = player.oBob;
		CameraType camera = client.options.getCameraType();
		boolean fabulous = Minecraft.useShaderTransparency();

		RenderTarget room = new TextureTarget(size, size, true, Minecraft.ON_OSX);
		try {
			client.gameRenderer.setPanoramicMode(true);
			client.gameRenderer.setRenderBlockOutline(false);
			client.options.setCameraType(CameraType.FIRST_PERSON);
			window.setWidth(size);
			window.setHeight(size);
			player.bob = player.oBob = 0.0F;
			if (fabulous) {
				client.levelRenderer.graphicsChanged();
			}
			for (int i = 0; i < directions.length; i++) {
				player.setYRot(directions[i][0]);
				player.setXRot(directions[i][1]);
				player.yRotO = directions[i][0];
				player.xRotO = directions[i][1];
				room.bindWrite(true);
				client.gameRenderer.renderLevel(DeltaTracker.ONE);
				develop.accept(room, i);
			}
		} finally {
			player.setYRot(yaw);
			player.setXRot(pitch);
			player.yRotO = oldYaw;
			player.xRotO = oldPitch;
			player.bob = bob;
			player.oBob = oldBob;
			window.setWidth(width);
			window.setHeight(height);
			client.options.setCameraType(camera);
			client.gameRenderer.setRenderBlockOutline(true);
			client.gameRenderer.setPanoramicMode(false);
			if (fabulous) {
				client.levelRenderer.graphicsChanged();
			}
			room.destroyBuffers();
			client.getMainRenderTarget().bindWrite(true);
		}
	}

	private void add(RenderTarget room, int index) {
		int left = index % COLUMNS * this.size;
		int bottom = index / COLUMNS * this.size;
		GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, room.frameBufferId);
		GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, this.pictures.frameBufferId);
		GlStateManager._glBlitFrameBuffer(0, 0, this.size, this.size, left, bottom, left + this.size, bottom + this.size, GL30.GL_COLOR_BUFFER_BIT, GL30.GL_NEAREST);
	}

	/** Parts of what the game draws can be see-through, but a picture may not be. */
	private void makeSolid() {
		this.pictures.bindWrite(true);
		GlStateManager._colorMask(false, false, false, true);
		GlStateManager._clearColor(0.0F, 0.0F, 0.0F, 1.0F);
		GlStateManager._clear(GL30.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
		GlStateManager._colorMask(true, true, true, true);
	}

	/** The average colour of the land where it meets the sky. */
	Vec3 horizon() {
		int rows = Math.max(1, this.size / 60);
		Vec3 sum = Vec3.ZERO;
		GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, this.pictures.frameBufferId);
		for (int side = 0; side < SIDES; side++) {
			sum = sum.add(average(side % COLUMNS * this.size, side / COLUMNS * this.size + this.size / 2 - rows * 2, this.size, rows));
		}
		Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
		return sum.scale(1.0 / SIDES);
	}

	/** The average colour of a part of the picture that is being read. */
	private static Vec3 average(int left, int bottom, int width, int height) {
		ByteBuffer pixels = BufferUtils.createByteBuffer(width * height * 4);
		GlStateManager._pixelStore(GL30.GL_PACK_ROW_LENGTH, 0);
		GL30.glReadPixels(left, bottom, width, height, GL30.GL_RGBA, GL30.GL_UNSIGNED_BYTE, pixels);
		long red = 0;
		long green = 0;
		long blue = 0;
		for (int i = 0; i < width * height * 4; i += 4) {
			red += pixels.get(i) & 255;
			green += pixels.get(i + 1) & 255;
			blue += pixels.get(i + 2) & 255;
		}
		return new Vec3(red, green, blue).scale(1.0 / (255.0 * width * height));
	}

	int texture() {
		return this.pictures.getColorTextureId();
	}

	/** Draws the pictures all around the camera, behind everything else. */
	void draw(Matrix4f view, float brightness, float alpha) {
		RenderSystem.depthMask(false);
		RenderSystem.disableCull();
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		RenderSystem.setShader(GameRenderer::getPositionTexShader);
		RenderSystem.setShaderColor(brightness, brightness, brightness, alpha);
		RenderSystem.setShaderTexture(0, this.texture());
		BufferBuilder corners = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
		for (int i = 0; i < DIRECTIONS.length; i++) {
			float yaw = DIRECTIONS[i][0];
			float pitch = DIRECTIONS[i][1];
			Vec3 ahead = Vec3.directionFromRotation(pitch, yaw);
			Vec3 up = Vec3.directionFromRotation(pitch - 90.0F, yaw);
			Vec3 right = Vec3.directionFromRotation(0.0F, yaw + 90.0F);
			this.corner(corners, view, ahead.subtract(right).subtract(up), i, 0);
			this.corner(corners, view, ahead.add(right).subtract(up), i, 1);
			this.corner(corners, view, ahead.add(right).add(up), i, 3);
			this.corner(corners, view, ahead.subtract(right).add(up), i, 2);
		}
		BufferUploader.drawWithShader(corners.buildOrThrow());
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		RenderSystem.disableBlend();
		RenderSystem.enableCull();
		RenderSystem.depthMask(true);
	}

	private void corner(BufferBuilder corners, Matrix4f view, Vec3 spot, int index, int corner) {
		// Stays half a pixel away from the picture next to it.
		float inset = 0.5F / this.size;
		float u = index % COLUMNS + ((corner & 1) == 0 ? inset : 1.0F - inset);
		float v = index / COLUMNS + (corner < 2 ? inset : 1.0F - inset);
		corners.addVertex(view, (float) spot.x * RADIUS, (float) spot.y * RADIUS, (float) spot.z * RADIUS).setUv(u / COLUMNS, v / ROWS);
	}

	void close() {
		this.pictures.destroyBuffers();
	}
}
