package shrinkbeyond.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.GpuFence;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.nio.ByteBuffer;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import shrinkbeyond.mixin.client.GameRendererAccessor;

/** Pictures of everything around the player in all six directions, next to each other in one texture. */
public final class Panorama {
	static final int FACES = 6;
	/** Yaw and pitch. The shader for blocks expects the same order. */
	private static final float[][] DIRECTIONS = {{0, 0}, {90, 0}, {180, 0}, {270, 0}, {0, -90}, {0, 90}};
	private static final int SIDES = 4;
	static final int COLUMNS = 3;
	static final int ROWS = 2;
	private static final float RADIUS = 60.0F;
	private static final int GROUND = 32;

	/** What to do with the next picture of the world once it is drawn, or null while nobody takes photos. */
	@Nullable
	private static Runnable shutter;

	private RenderTarget pictures;
	/** How wide one picture is. */
	private int size;
	/** Whether it is also known how far away everything is. */
	private final boolean distances;

	private Panorama(int size, boolean distances) {
		this.distances = distances;
		this.create(size);
	}

	private void create(int size) {
		this.size = size;
		this.pictures = new TextureTarget(
			"Shrink Beyond pictures", size * COLUMNS, size * ROWS, GpuFormat.RGBA8_UNORM, this.distances ? GpuFormat.D32_FLOAT : null
		);
	}

	/** As sharp as what is on the screen right now. */
	static Panorama take(Minecraft client) {
		return take(client, Math.clamp(client.getWindow().getHeight() * 3 / 2, 512, 2048), false, face -> {
		});
	}

	/**
	 * @param distances whether to remember how far away everything is
	 * @param taken called after each picture, while the game still knows how it looked at it
	 */
	static Panorama take(Minecraft client, int size, boolean distances, IntConsumer taken) {
		Panorama panorama = new Panorama(size, distances);
		photograph(client, size, DIRECTIONS, face -> {
			panorama.add(client.gameRenderer.mainRenderTarget(), face);
			taken.accept(face);
		});
		panorama.makeSolid();
		return panorama;
	}

	static Panorama blank(int size, boolean distances) {
		return new Panorama(size, distances);
	}

	int size() {
		return this.size;
	}

	/** The colour of the ground right below the player, without all the details that only players this small can see. */
	static Vec3 ground(Minecraft client) {
		Panorama photo = new Panorama(GROUND, false);
		PixelShader.setPlain(true);
		try {
			photograph(client, GROUND, new float[][] {{0, 90}}, face -> photo.add(client.gameRenderer.mainRenderTarget(), face));
			return photo.average(GROUND / 2 - 1, GROUND / 2 - 1, 2, 2);
		} finally {
			PixelShader.setPlain(false);
			photo.close();
		}
	}

	/** Whether the world is being photographed right now. Things that come and go, like dust, do not belong in a picture. */
	public static boolean isPhotographing() {
		return shutter != null;
	}

	/** Called when the world is drawn, and before the hand is. */
	public static void develop() {
		if (shutter != null) {
			shutter.run();
		}
	}

	private static void photograph(Minecraft client, int size, float[][] directions, IntConsumer develop) {
		LocalPlayer player = client.player;
		Window window = client.getWindow();
		GameRenderer renderer = client.gameRenderer;
		Camera camera = renderer.mainCamera();
		int width = window.getWidth();
		int height = window.getHeight();
		float yaw = player.getYRot();
		float oldYaw = player.yRotO;
		float pitch = player.getXRot();
		float oldPitch = player.xRotO;
		CameraType type = client.options.getCameraType();
		try {
			camera.enablePanoramicMode();
			renderer.setRenderBlockOutline(false);
			client.options.setCameraType(CameraType.FIRST_PERSON);
			window.setWidth(size);
			window.setHeight(size);
			renderer.resize(size, size);
			for (int i = 0; i < directions.length; i++) {
				int index = i;
				shutter = () -> develop.accept(index);
				player.setYRot(directions[i][0]);
				player.setXRot(directions[i][1]);
				player.yRotO = directions[i][0];
				player.xRotO = directions[i][1];
				renderer.update(DeltaTracker.ONE);
				renderer.extract(DeltaTracker.ONE, true);
				renderer.renderLevel();
				finish(client);
			}
		} finally {
			shutter = null;
			player.setYRot(yaw);
			player.setXRot(pitch);
			player.yRotO = oldYaw;
			player.xRotO = oldPitch;
			window.setWidth(width);
			window.setHeight(height);
			renderer.resize(width, height);
			client.options.setCameraType(type);
			renderer.setRenderBlockOutline(true);
			camera.disablePanoramicMode();
		}
	}

	/**
	 * Ends the picture the way the game ends a frame. Until then everything that is drawn shares one fog and one set of
	 * clouds, so the pictures would all get those of whatever is drawn last.
	 */
	private static void finish(Minecraft client) {
		RenderSystem.getDynamicUniforms().reset();
		((GameRendererAccessor) client.gameRenderer).shrinkbeyond$fog().endFrame();
		client.levelRenderer.endFrame();
		client.gameRenderer.renderBuffers().endFrame();
		RenderSystem.getDevice().createCommandEncoder().submit();
	}

	private void add(RenderTarget room, int index) {
		this.copy(room, 0, 0, this.left(index), this.bottom(index), this.size, this.size, this.distances);
	}

	/** Takes over all pictures of another one that is just as sharp. */
	void copy(Panorama from) {
		this.copy(from.pictures, 0, 0, 0, 0, this.size * COLUMNS, this.size * ROWS, false);
	}

	/** Only one of them, with the distances if both know those. */
	void copy(Panorama from, int face) {
		this.copy(from.pictures, this.left(face), this.bottom(face), this.left(face), this.bottom(face), this.size, this.size, this.distances && from.distances);
	}

	private void copy(RenderTarget from, int fromLeft, int fromBottom, int left, int bottom, int width, int height, boolean distances) {
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		encoder.copyTextureToTexture(from.getColorTexture(), this.pictures.getColorTexture(), 0, left, bottom, fromLeft, fromBottom, width, height);
		if (distances) {
			encoder.copyTextureToTexture(from.getDepthTexture(), this.pictures.getDepthTexture(), 0, left, bottom, fromLeft, fromBottom, width, height);
		}
	}

	private int left(int face) {
		return face % COLUMNS * this.size;
	}

	private int bottom(int face) {
		return face / COLUMNS * this.size;
	}

	/** Whatever is drawn meanwhile goes into one of the pictures. */
	void paint(int face, Runnable drawing) {
		Brush.onto("picture", this.pictures, () -> {
			Brush.part(this.left(face), this.bottom(face), this.size, this.size);
			drawing.run();
		});
	}

	/**
	 * Draws creatures into one of the pictures. They count from where it was taken.
	 *
	 * @param view the way the camera looked
	 */
	void populate(int face, Matrix4f view, Consumer<SubmitNodeCollector> creatures) {
		Puppets.draw("creatures", this.pictures, pass -> pass.setViewport(this.left(face), this.bottom(face), this.size, this.size), view, creatures);
	}

	/** Whatever is drawn meanwhile goes into all of them together. */
	void paint(Runnable drawing) {
		Brush.onto("pictures", this.pictures, drawing);
	}

	/** Draws all of the pictures flat over everything that is being painted. */
	void spread(Brush.Mix mix) {
		Brush.flat(() -> Brush.draw(mix, Brush.Place.FRONT, this.texture(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR), corners -> {
			corners.addVertex(-1.0F, -1.0F, 0.0F).setUv(0.0F, 0.0F);
			corners.addVertex(1.0F, -1.0F, 0.0F).setUv(1.0F, 0.0F);
			corners.addVertex(1.0F, 1.0F, 0.0F).setUv(1.0F, 1.0F);
			corners.addVertex(-1.0F, 1.0F, 0.0F).setUv(0.0F, 1.0F);
		}));
	}

	/** Starts over, empty, with pictures this wide. */
	void resize(int size) {
		this.pictures.destroyBuffers();
		this.create(size);
	}

	/** Parts of what the game draws can be see-through, but a picture may not be. */
	private void makeSolid() {
		this.paint(() -> Brush.flat(() -> Brush.draw(Brush.Mix.SOLIDNESS, Brush.Place.FRONT, corners -> {
			corners.addVertex(-1.0F, -1.0F, 0.0F).setColor(0xFF000000);
			corners.addVertex(1.0F, -1.0F, 0.0F).setColor(0xFF000000);
			corners.addVertex(1.0F, 1.0F, 0.0F).setColor(0xFF000000);
			corners.addVertex(-1.0F, 1.0F, 0.0F).setColor(0xFF000000);
		})));
	}

	/** The average colour of the land where it meets the sky. */
	Vec3 horizon() {
		int rows = Math.max(1, this.size / 60);
		Vec3 sum = Vec3.ZERO;
		for (int side = 0; side < SIDES; side++) {
			sum = sum.add(this.average(this.left(side), this.bottom(side) + this.size / 2 - rows * 2, this.size, rows));
		}
		return sum.scale(1.0 / SIDES);
	}

	/** The average colour of a part of the pictures. Takes a moment, because everything has to be drawn first. */
	private Vec3 average(int left, int bottom, int width, int height) {
		int size = width * height * Integer.BYTES;
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		try (GpuBuffer buffer = RenderSystem.getDevice().createBuffer(() -> "Shrink Beyond average", GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, size)) {
			encoder.copyTextureToBuffer(this.pictures.getColorTexture(), buffer, 0L, 0, left, bottom, width, height);
			try (GpuFence done = encoder.createFence()) {
				encoder.submit();
				done.awaitCompletion(-1L);
			}
			long red = 0;
			long green = 0;
			long blue = 0;
			try (GpuBufferSlice.MappedView view = buffer.map(true, false)) {
				ByteBuffer pixels = view.data();
				for (int i = 0; i < size; i += Integer.BYTES) {
					red += pixels.get(i) & 255;
					green += pixels.get(i + 1) & 255;
					blue += pixels.get(i + 2) & 255;
				}
			}
			return new Vec3(red, green, blue).scale(1.0 / (255.0 * width * height));
		}
	}

	GpuTextureView texture() {
		return this.pictures.getColorTextureView();
	}

	/** Draws the pictures all around the camera, behind everything else. */
	void draw(float brightness, float alpha) {
		Brush.tinted(brightness, brightness, brightness, alpha, () -> Brush.draw(
			Brush.Mix.GLASS, Brush.Place.FRONT, this.texture(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR), this::corners
		));
	}

	private void corners(BufferBuilder corners) {
		for (int i = 0; i < DIRECTIONS.length; i++) {
			float yaw = DIRECTIONS[i][0];
			float pitch = DIRECTIONS[i][1];
			Vec3 ahead = Vec3.directionFromRotation(pitch, yaw);
			Vec3 up = Vec3.directionFromRotation(pitch - 90.0F, yaw);
			Vec3 right = Vec3.directionFromRotation(0.0F, yaw + 90.0F);
			this.corner(corners, ahead.subtract(right).subtract(up), i, 0);
			this.corner(corners, ahead.add(right).subtract(up), i, 1);
			this.corner(corners, ahead.add(right).add(up), i, 3);
			this.corner(corners, ahead.subtract(right).add(up), i, 2);
		}
	}

	private void corner(BufferBuilder corners, Vec3 spot, int index, int corner) {
		// Stays half a pixel away from the picture next to it.
		float inset = 0.5F / this.size;
		float u = index % COLUMNS + ((corner & 1) == 0 ? inset : 1.0F - inset);
		float v = index / COLUMNS + (corner < 2 ? inset : 1.0F - inset);
		corners.addVertex((float) spot.x * RADIUS, (float) spot.y * RADIUS, (float) spot.z * RADIUS).setUv(u / COLUMNS, v / ROWS);
	}

	void close() {
		this.pictures.destroyBuffers();
	}
}
