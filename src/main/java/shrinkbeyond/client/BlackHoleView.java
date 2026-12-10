package shrinkbeyond.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL30;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.giant.BlackHole;

/**
 * What the black hole looks like to the one it comes for: a warm light creeping in from behind, then the hole itself,
 * which stretches the view and swallows it whole. The hole is drawn by a shader that bends light the way it would, with
 * a glow around the bright parts.
 */
final class BlackHoleView {
	/** The radius of its event horizon in blocks. The black circle one sees is about two and a half times as wide. */
	private static final double RADIUS = 2.9;
	/** The light takes this many ticks to get as strong as it gets. */
	private static final double LIGHTING_UP = 80.0;

	@Nullable
	private static ShaderInstance lens;
	@Nullable
	private static ShaderInstance blur;
	/** What was behind the hole, and the light that spreads from it, at half and a quarter of the size of the screen. */
	@Nullable
	private static RenderTarget behind;
	private static RenderTarget half;
	private static RenderTarget halfTurned;
	private static RenderTarget quarter;
	private static RenderTarget quarterTurned;
	/** Which way the disk around it faces, set so that the one it comes for sees it nearly from the side. */
	private static Vec3 diskUp = new Vec3(0.0, 1.0, 0.0);
	private static Vec3 diskSide = new Vec3(1.0, 0.0, 0.0);

	@Nullable
	private static Vec3 at;
	private static long litSince;
	private static long pulledSince = -1;
	private static Vec3 pulledFrom = Vec3.ZERO;

	private BlackHoleView() {
	}

	static void register(IEventBus modBus) {
		modBus.addListener((RegisterShadersEvent event) -> {
			try {
				event.registerShader(shader(event, "black_hole"), loaded -> lens = loaded);
				event.registerShader(shader(event, "black_hole_blur"), loaded -> blur = loaded);
			} catch (IOException error) {
				throw new UncheckedIOException(error);
			}
		});
		// Spiralling in.
		MinecraftForge.EVENT_BUS.addListener((ViewportEvent.ComputeCameraAngles event) -> {
			double pull = pull((float) event.getPartialTick());
			if (pull > 0.0) {
				event.setRoll(event.getRoll() + (float) (80.0 * pull * pull));
			}
		});
	}

	private static ShaderInstance shader(RegisterShadersEvent event, String name) throws IOException {
		return new ShaderInstance(event.getResourceProvider(), ShrinkBeyond.id(name), DefaultVertexFormat.POSITION);
	}

	/** The server says which way from the player it is, and whether it is pulling them in yet. */
	static void show(Vec3 way, boolean pulling) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (player == null || client.level == null) {
			return;
		}
		if (at == null) {
			at = player.getEyePosition().add(way.scale(BlackHole.FAR));
			litSince = client.level.getGameTime();
			// Nearly from the side, a little from above, and a bit aslant.
			Vec3 towards = way.scale(-1.0);
			Vec3 up = new Vec3(0.0, 1.0, 0.0).subtract(towards.scale(towards.y));
			if (up.lengthSqr() < 0.05) {
				up = new Vec3(0.0, 0.0, 1.0).subtract(towards.scale(towards.z));
			}
			up = up.normalize();
			up = up.scale(Math.cos(0.14)).add(up.cross(towards).scale(Math.sin(0.14)));
			diskUp = up.scale(Math.cos(0.15)).add(towards.scale(Math.sin(0.15))).normalize();
			diskSide = diskUp.cross(towards).normalize();
		}
		if (pulling && pulledSince < 0) {
			pulledSince = client.level.getGameTime();
			pulledFrom = player.position();
		}
	}

	static void reset() {
		at = null;
		pulledSince = -1;
	}

	/** How far in they are, from 0 for not being pulled at all to 1 for gone. */
	static double pull(float partialTick) {
		Minecraft client = Minecraft.getInstance();
		return pulledSince < 0 || client.level == null ? 0.0
			: Mth.clamp((client.level.getGameTime() - pulledSince + partialTick) / BlackHole.PULL_TICKS, 0.0, 1.0);
	}

	static boolean isPulling() {
		return pulledSince >= 0;
	}

	/** Inside it there is nothing to see, not even stars. */
	static boolean hasSwallowed() {
		return pull(0.0F) >= 0.97;
	}

	static void tick(LocalPlayer player) {
		if (at == null || !isPulling()) {
			return;
		}
		double pull = pull(1.0F);
		// Slowly at first, then all at once.
		Vec3 next = pulledFrom.lerp(at.subtract(0.0, player.getEyeHeight(), 0.0), pull * pull);
		player.setDeltaMovement(next.subtract(player.position()));
		// And there is no looking away.
		Vec3 to = at.subtract(player.getEyePosition()).normalize();
		float yaw = (float) (Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG);
		float pitch = (float) (-Math.asin(Mth.clamp(to.y, -1.0, 1.0)) * Mth.RAD_TO_DEG);
		float hold = (float) (0.04 + 0.2 * pull);
		player.setYRot(Mth.rotLerp(hold, player.getYRot(), yaw));
		player.setXRot(Mth.lerp(hold, player.getXRot(), pitch));
		GiantClient.shake((float) (0.12 * pull));
	}

	/** How much of its light falls on something that faces this way, from 0 to 1. */
	static float warmth(Vector3f facing, Vec3 from) {
		if (at == null) {
			return 0.0F;
		}
		Vector3f way = at.subtract(from).toVector3f().normalize();
		return strength() * Mth.clamp(facing.dot(way) * 0.9F + 0.1F, 0.0F, 1.0F);
	}

	private static float strength() {
		Minecraft client = Minecraft.getInstance();
		return at == null || client.level == null ? 0.0F : (float) Mth.clamp((client.level.getGameTime() - litSince) / LIGHTING_UP, 0.0, 1.0);
	}

	/** The light and the dark over everything else. */
	static void draw(Camera camera, float partialTick) {
		Minecraft client = Minecraft.getInstance();
		if (at == null || client.level == null || hasSwallowed()) {
			return;
		}
		double time = client.level.getGameTime() % 24000 + partialTick;
		drawGlowFromBehind(camera, at.subtract(camera.getPosition()), time);
		float dark = (float) Mth.smoothstep(Mth.clamp((pull(partialTick) - 0.86) / 0.11, 0.0, 1.0));
		if (dark > 0.0F) {
			cover(camera, Glow.colour(0x000000, dark));
		}
	}

	/** The hole itself, drawn right after the stars, which it bends. Everything closer is drawn over it. */
	static void drawSky(Camera camera, Matrix4f view, float partialTick) {
		Minecraft client = Minecraft.getInstance();
		if (at == null || lens == null || blur == null || client.level == null || hasSwallowed() || Panorama.isPhotographing()) {
			return;
		}
		RenderTarget screen = client.getMainRenderTarget();
		prepare(screen.width, screen.height);
		GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, screen.frameBufferId);
		GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, behind.frameBufferId);
		GlStateManager._glBlitFrameBuffer(0, 0, screen.width, screen.height, 0, 0, behind.width, behind.height, GL30.GL_COLOR_BUFFER_BIT, GL30.GL_NEAREST);

		Matrix4f toScreen = new Matrix4f(RenderSystem.getProjectionMatrix()).mul(view);
		Vec3 eye = camera.getPosition().subtract(at).scale(1.0 / RADIUS);
		float shine = Math.min(1.0F, strength() * 2.0F);
		lens.safeGetUniform("ToWorld").set(new Matrix4f(toScreen).invert());
		lens.safeGetUniform("ToScreen").set(toScreen);
		lens.safeGetUniform("Eye").set((float) eye.x, (float) eye.y, (float) eye.z);
		lens.safeGetUniform("DiskUp").set((float) diskUp.x, (float) diskUp.y, (float) diskUp.z);
		lens.safeGetUniform("DiskSide").set((float) diskSide.x, (float) diskSide.y, (float) diskSide.z);
		lens.safeGetUniform("Age").set((client.level.getGameTime() - litSince + partialTick) / 20.0F);
		lens.safeGetUniform("Shine").set(shine);
		lens.safeGetUniform("Pull").set((float) pull(partialTick));

		RenderSystem.disableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.disableCull();
		// The game leaves the mixing of colours to whoever draws, whatever the shader's own settings say.
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		pass(lens, behind, screen);
		// The bright parts bleed light into the dark around them.
		RenderSystem.disableBlend();
		spread(screen, half, 1.5F / half.width, 0.0F, 0.6F);
		spread(half, halfTurned, 0.0F, 1.5F / half.height, 0.0F);
		spread(halfTurned, quarter, 2.5F / quarter.width, 0.0F, 0.0F);
		spread(quarter, quarterTurned, 0.0F, 2.5F / quarter.height, 0.0F);
		RenderSystem.enableBlend();
		RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
		add(halfTurned, screen, 0.55F * shine);
		add(quarterTurned, screen, 0.8F * shine);
		RenderSystem.defaultBlendFunc();
		RenderSystem.disableBlend();
		RenderSystem.enableCull();
		RenderSystem.depthMask(true);
		RenderSystem.enableDepthTest();
		screen.bindWrite(true);
	}

	private static void spread(RenderTarget from, RenderTarget to, float stepX, float stepY, float threshold) {
		blur.safeGetUniform("Step").set(stepX, stepY);
		blur.safeGetUniform("Threshold").set(threshold);
		blur.safeGetUniform("Strength").set(1.0F);
		pass(blur, from, to);
	}

	private static void add(RenderTarget light, RenderTarget screen, float strength) {
		blur.safeGetUniform("Step").set(0.0F, 0.0F);
		blur.safeGetUniform("Threshold").set(0.0F);
		blur.safeGetUniform("Strength").set(strength);
		pass(blur, light, screen);
	}

	/** Runs a shader over every spot of the picture it draws to. */
	private static void pass(ShaderInstance shader, RenderTarget from, RenderTarget to) {
		to.bindWrite(true);
		RenderSystem.setShader(() -> shader);
		RenderSystem.setShaderTexture(0, from.getColorTextureId());
		BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
		buffer.addVertex(-1.0F, -1.0F, 0.0F);
		buffer.addVertex(1.0F, -1.0F, 0.0F);
		buffer.addVertex(1.0F, 1.0F, 0.0F);
		buffer.addVertex(-1.0F, 1.0F, 0.0F);
		BufferUploader.drawWithShader(buffer.buildOrThrow());
	}

	private static void prepare(int width, int height) {
		if (behind != null && behind.width == width && behind.height == height) {
			return;
		}
		close();
		behind = picture(width, height);
		half = picture(width / 2, height / 2);
		halfTurned = picture(width / 2, height / 2);
		quarter = picture(width / 4, height / 4);
		quarterTurned = picture(width / 4, height / 4);
	}

	private static RenderTarget picture(int width, int height) {
		RenderTarget target = new TextureTarget(Math.max(1, width), Math.max(1, height), false, Minecraft.ON_OSX);
		target.setFilterMode(GL30.GL_LINEAR);
		return target;
	}

	/** Gives back the memory of the pictures. */
	static void close() {
		if (behind != null) {
			for (RenderTarget target : new RenderTarget[] {behind, half, halfTurned, quarter, quarterTurned}) {
				target.destroyBuffers();
			}
			behind = null;
		}
	}

	/** While it is out of view, its light shines in from the side of the screen it is on, or from all round when behind. */
	private static void drawGlowFromBehind(Camera camera, Vec3 centre, double time) {
		Vector3f way = centre.toVector3f().normalize();
		float ahead = way.dot(camera.getLookVector());
		float seen = (float) Mth.smoothstep(Mth.clamp((ahead - 0.45F) / 0.4F, 0.0F, 1.0F));
		float strength = strength() * (1.0F - seen) * (0.85F + 0.15F * (float) Math.sin(time * 0.15));
		if (strength <= 0.01F) {
			return;
		}
		float side = -way.dot(camera.getLeftVector());
		float high = way.dot(camera.getUpVector());
		float behind = Math.max(0.0F, -ahead);
		Matrix4f projection = RenderSystem.getProjectionMatrix();
		float width = 1.0F / projection.m00();
		float height = 1.0F / projection.m11();
		// Rings around the middle of the screen, from nothing to bright beyond its corners.
		double[] radius = {0.6, 1.05, 1.9};
		double[] bright = {0.0, 0.35, 1.0};
		Glow.draw(true, true, buffer -> {
			for (int i = 0; i < 64; i++) {
				for (int band = 0; band < 2; band++) {
					for (int corner = 0; corner < 4; corner++) {
						double angle = (corner == 0 || corner == 3 ? i : i + 1) % 64 * Mth.TWO_PI / 64.0;
						int ring = band + (corner >= 2 ? 1 : 0);
						double x = Math.cos(angle);
						double y = Math.sin(angle);
						double from = Mth.clamp(Math.max(0.0, side * x + high * y) + 0.6 * behind, 0.0, 1.0);
						Vec3 spot = onScreen(camera, (float) (x * radius[ring] * width), (float) (y * radius[ring] * height));
						Glow.corner(buffer, spot, Glow.colour(0xFF9A3C, bright[ring] * strength * from));
					}
				}
			}
		});
	}

	private static void cover(Camera camera, int colour) {
		// The view gets very wide on the way in, and rolls, so this reaches far past the corners.
		Matrix4f projection = RenderSystem.getProjectionMatrix();
		float reach = 4.0F * (1.0F / projection.m00() + 1.0F / projection.m11());
		Glow.draw(false, true, buffer -> {
			Glow.corner(buffer, onScreen(camera, -reach, -reach), colour);
			Glow.corner(buffer, onScreen(camera, reach, -reach), colour);
			Glow.corner(buffer, onScreen(camera, reach, reach), colour);
			Glow.corner(buffer, onScreen(camera, -reach, reach), colour);
		});
	}

	/** A spot one block in front of the camera, this far to the right of and above the middle of the screen. */
	private static Vec3 onScreen(Camera camera, float right, float up) {
		Vector3f spot = new Vector3f(camera.getLookVector())
			.add(new Vector3f(camera.getLeftVector()).mul(-right))
			.add(new Vector3f(camera.getUpVector()).mul(up));
		return new Vec3(spot);
	}
}
