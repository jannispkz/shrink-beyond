package shrinkbeyond.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.depth.Creature;
import shrinkbeyond.depth.Depth;

/**
 * Keeps the pictures of the place above the gap alive. Creatures are not part of the photo that stays. They are drawn
 * into a copy of it again and again, hidden behind whatever was closer than them. And everything is a bit out of focus,
 * because nobody that small can see that far.
 */
final class LivingView {
	/** How far apart things blur together, as a part of the width of one picture. */
	private static final float BLUR = 0.004F;

	private static ShaderInstance softFocus;

	/** What everyone sees. */
	private final Panorama shown;
	/** The place without creatures, with how far away everything was. */
	private Panorama empty;
	/** The same with the creatures in it. */
	private final Panorama living;
	/** The place as sharp as it was, and out of focus. Both only while the eyes get used to it. */
	@Nullable
	private Panorama sharp;
	@Nullable
	private Panorama soft;

	private final Matrix4f[] projections = new Matrix4f[Panorama.FACES];
	private final Matrix4f[] views = new Matrix4f[Panorama.FACES];
	/** Which pictures had creatures in them last time. */
	private final boolean[] busy = new boolean[Panorama.FACES];
	private Vec3 eyes = Vec3.ZERO;
	private final boolean netherLight;

	private LivingView(Minecraft client, Panorama shown) {
		this.shown = shown;
		this.netherLight = client.level.effects().constantAmbientLight();
		int size = shown.size() / 2;
		Giants.setPhotographing(true);
		try {
			this.empty = Panorama.take(client, size, true, face -> {
				Camera camera = client.gameRenderer.getMainCamera();
				this.projections[face] = new Matrix4f(RenderSystem.getProjectionMatrix());
				this.views[face] = new Matrix4f().rotation(camera.rotation().conjugate(new Quaternionf()));
				this.eyes = camera.getPosition();
			});
		} finally {
			Giants.setPhotographing(false);
		}
		this.living = Panorama.blank(size, true);
		this.sharp = Panorama.blank(shown.size(), false);
		this.sharp.copy(shown);
		client.getMainRenderTarget().bindWrite(true);
	}

	/** Called while the player is still in the place they are about to leave. */
	static LivingView of(Minecraft client, Panorama shown) {
		LivingView view = new LivingView(client, shown);
		Giants.remember(Creature.around(client.level, view.eyes, client.player));
		return view;
	}

	static void register(IEventBus modBus) {
		modBus.addListener((RegisterShadersEvent event) -> {
			try {
				event.registerShader(
					new ShaderInstance(event.getResourceProvider(), ShrinkBeyond.id("soft_focus"), DefaultVertexFormat.POSITION_TEX),
					shader -> softFocus = shader
				);
			} catch (IOException exception) {
				throw new UncheckedIOException(exception);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((TickEvent.RenderTickEvent.Pre event) -> {
			Minecraft client = Minecraft.getInstance();
			LivingView view = current(client);
			if (view != null) {
				view.update(client, client.getTimer().getGameTimeDeltaPartialTick(false));
			}
		});
		MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent.Post event) -> {
			Minecraft client = Minecraft.getInstance();
			LivingView view = current(client);
			// They hold still until the eyes got used to them, or they would be seen twice.
			if (view != null && view.sharp == null && !client.isPaused()) {
				Giants.tick(client.level);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
			Giants.clear();
			OldPlace.forget();
		});
	}

	/** Null unless the player can see the place above. */
	@Nullable
	private static LivingView current(Minecraft client) {
		return client.level != null && client.player != null && Depth.of(client.level) == Depth.GAP ? OldPlace.living() : null;
	}

	private void update(Minecraft client, float partialTick) {
		RenderSystem.backupProjectionMatrix();
		Matrix4fStack modelView = RenderSystem.getModelViewStack();
		modelView.pushMatrix();
		try {
			if (this.sharp != null) {
				this.adjust(client, partialTick);
			} else {
				for (int face = 0; face < Panorama.FACES; face++) {
					boolean now = Giants.isAnyIn(client.level, this.frustum(face));
					if (now || this.busy[face]) {
						this.develop(client, face, this.shown, partialTick);
					}
					this.busy[face] = now;
				}
			}
		} finally {
			modelView.popMatrix();
			RenderSystem.applyModelViewMatrix();
			RenderSystem.restoreProjectionMatrix();
			RenderSystem.depthMask(true);
			RenderSystem.enableDepthTest();
			client.getMainRenderTarget().bindWrite(true);
		}
	}

	/** The eyes lose focus while the player arrives. */
	private void adjust(Minecraft client, float partialTick) {
		float focus = TravelView.before() == this.shown ? TravelView.progress() : 1.0F;
		if (this.soft == null) {
			this.soft = Panorama.blank(this.living.size(), false);
			for (int face = 0; face < Panorama.FACES; face++) {
				// The same moment within a tick as in the photo.
				this.develop(client, face, this.soft, 1.0F);
			}
		}
		if (focus < 1.0F) {
			this.shown.copy(this.sharp);
			flat();
			this.shown.paint();
			RenderSystem.enableBlend();
			RenderSystem.defaultBlendFunc();
			RenderSystem.setShader(GameRenderer::getPositionTexShader);
			RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, focus);
			// Only the colours fade. Blending would make the picture itself see-through too.
			RenderSystem.colorMask(true, true, true, false);
			this.soft.spread();
			RenderSystem.colorMask(true, true, true, true);
			RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
			RenderSystem.disableBlend();
			return;
		}
		this.sharp.close();
		this.sharp = null;
		this.soft.close();
		this.soft = null;
		this.shown.resize(this.living.size());
		for (int face = 0; face < Panorama.FACES; face++) {
			this.develop(client, face, this.shown, partialTick);
			this.busy[face] = true;
		}
	}

	/** Draws one picture of the place with whoever is in it right now. */
	private void develop(Minecraft client, int face, Panorama onto, float partialTick) {
		this.living.copy(this.empty, face);
		Frustum frustum = this.frustum(face);
		if (Giants.isAnyIn(client.level, frustum)) {
			this.drawGiants(client, face, frustum, partialTick);
		}
		flat();
		onto.paint(face);
		RenderSystem.setShader(() -> softFocus);
		softFocus.safeGetUniform("Blur").set(BLUR / Panorama.COLUMNS, BLUR / Panorama.ROWS);
		this.living.spread(face);
	}

	private void drawGiants(Minecraft client, int face, Frustum frustum, float partialTick) {
		this.living.paint(face);
		RenderSystem.setProjectionMatrix(this.projections[face], VertexSorting.DISTANCE_TO_ORIGIN);
		RenderSystem.getModelViewStack().identity().mul(this.views[face]);
		RenderSystem.applyModelViewMatrix();
		RenderSystem.enableDepthTest();
		RenderSystem.depthMask(true);
		FogRenderer.setupNoFog();
		if (this.netherLight) {
			Lighting.setupNetherLevel();
		} else {
			Lighting.setupLevel();
		}

		EntityRenderDispatcher dispatcher = client.getEntityRenderDispatcher();
		dispatcher.prepare(client.level, new Eyes(this.eyes), null);
		// Name tags face whoever is looking at the picture now.
		dispatcher.overrideCameraOrientation(client.gameRenderer.getMainCamera().rotation());
		dispatcher.setRenderShadow(false);
		// Otherwise some of it would be drawn somewhere else when the graphics are fabulous.
		client.gameRenderer.setPanoramicMode(true);
		try {
			MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
			Giants.draw(client.level, frustum, this.eyes, partialTick, buffers);
			buffers.endBatch();
		} finally {
			client.gameRenderer.setPanoramicMode(false);
			dispatcher.setRenderShadow(true);
		}
	}

	/** Gets ready to draw one picture straight onto another. */
	private static void flat() {
		RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
		RenderSystem.getModelViewStack().identity();
		RenderSystem.applyModelViewMatrix();
		RenderSystem.disableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.disableBlend();
	}

	private Frustum frustum(int face) {
		Frustum frustum = new Frustum(this.views[face], this.projections[face]);
		frustum.prepare(this.eyes.x, this.eyes.y, this.eyes.z);
		return frustum;
	}

	void close() {
		this.empty.close();
		this.living.close();
		if (this.sharp != null) {
			this.sharp.close();
		}
		if (this.soft != null) {
			this.soft.close();
		}
	}

	/** Where the player looked from, for the parts of the game that want to know how far away something is. */
	private static final class Eyes extends Camera {
		private Eyes(Vec3 position) {
			this.setPosition(position);
		}
	}
}
