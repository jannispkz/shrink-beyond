package shrinkbeyond.client;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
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

	private static final int NUMBERS = 32;
	private static final RenderPipeline SOFT_FOCUS = Brush.shader(
		"soft_focus", Brush.Mix.COVER, BindGroupLayout.builder().withUniform("Sampler0", UniformType.COMBINED_IMAGE_SAMPLER).withUniform("Focus", UniformType.UNIFORM_BUFFER).build()
	);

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

	/** How the game drew the photo, so that whatever is drawn into it fits. */
	private final ProjectionMatrixBuffer lens = new ProjectionMatrixBuffer("Shrink Beyond old place");
	private Matrix4f projection = new Matrix4f();
	private float farthest;
	private final Matrix4f[] views = new Matrix4f[Panorama.FACES];
	/** Which pictures had creatures in them last time. */
	private final boolean[] busy = new boolean[Panorama.FACES];
	private Vec3 eyes = Vec3.ZERO;
	private final CardinalLighting.Type light;

	private LivingView(Minecraft client, Panorama shown) {
		this.shown = shown;
		this.light = client.level.dimensionType().cardinalLightType();
		int size = shown.size() / 2;
		Giants.setPhotographing(true);
		try {
			this.empty = Panorama.take(client, size, true, face -> {
				CameraRenderState camera = Skies.state();
				this.projection = new Matrix4f(camera.projectionMatrix);
				this.farthest = camera.depthFar;
				this.views[face] = new Matrix4f(camera.viewRotationMatrix);
				this.eyes = camera.pos;
			});
		} finally {
			Giants.setPhotographing(false);
		}
		this.living = Panorama.blank(size, true);
		this.sharp = Panorama.blank(shown.size(), false);
		this.sharp.copy(shown);
	}

	/** Called while the player is still in the place they are about to leave. */
	static LivingView of(Minecraft client, Panorama shown) {
		LivingView view = new LivingView(client, shown);
		Giants.remember(Creature.around(client.level, view.eyes, client.player));
		return view;
	}

	static void register() {
		TickEvent.RenderTickEvent.Pre.BUS.addListener(event -> {
			Minecraft client = Minecraft.getInstance();
			LivingView view = current(client);
			if (view != null) {
				view.update(client, client.getDeltaTracker().getGameTimeDeltaPartialTick(false));
			}
		});
		TickEvent.ClientTickEvent.Post.BUS.addListener(event -> {
			Minecraft client = Minecraft.getInstance();
			LivingView view = current(client);
			// They hold still until the eyes got used to them, or they would be seen twice.
			if (view != null && view.sharp == null && !client.isPaused()) {
				Giants.tick(client.level);
			}
		});
		ClientPlayerNetworkEvent.LoggingOut.BUS.addListener(event -> {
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
		if (this.sharp != null) {
			this.adjust(client, partialTick);
			return;
		}
		for (int face = 0; face < Panorama.FACES; face++) {
			boolean now = Giants.isAnyIn(client.level, this.frustum(face));
			if (now || this.busy[face]) {
				this.develop(client, face, this.shown, partialTick);
			}
			this.busy[face] = now;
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
			this.shown.paint(() -> Brush.tinted(1.0F, 1.0F, 1.0F, focus, () -> this.soft.spread(Brush.Mix.FADE)));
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
		onto.paint(face, () -> {
			Brush.give("Sampler0", this.living.texture(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			Brush.give("Focus", NUMBERS, numbers -> numbers
				.putVec2((float) (face % Panorama.COLUMNS) / Panorama.COLUMNS, (float) (face / Panorama.COLUMNS) / Panorama.ROWS)
				.putVec2(1.0F / Panorama.COLUMNS, 1.0F / Panorama.ROWS)
				.putVec2(BLUR / Panorama.COLUMNS, BLUR / Panorama.ROWS)
			);
			Brush.everywhere(SOFT_FOCUS);
		});
	}

	private void drawGiants(Minecraft client, int face, Frustum frustum, float partialTick) {
		Lighting lighting = client.gameRenderer.lighting();
		CameraRenderState camera = new CameraRenderState();
		camera.pos = this.eyes;
		camera.viewRotationMatrix = this.views[face];
		camera.projectionMatrix = this.projection;
		// Name tags face whoever is looking at the picture now.
		camera.orientation.set(client.gameRenderer.mainCamera().rotation());
		RenderSystem.backupProjectionMatrix();
		RenderSystem.setProjectionMatrix(this.lens.getBuffer(this.projection), ProjectionType.PERSPECTIVE);
		lighting.updateLevel(this.light);
		lighting.setupFor(Lighting.Entry.LEVEL);
		client.getEntityRenderDispatcher().prepare(new Eyes(this.eyes), null);
		try {
			this.living.populate(face, this.views[face], drawing -> Giants.draw(client.level, frustum, camera, partialTick, drawing));
		} finally {
			RenderSystem.restoreProjectionMatrix();
			lighting.updateLevel(client.level.dimensionType().cardinalLightType());
			client.getEntityRenderDispatcher().prepare(client.gameRenderer.mainCamera(), client.crosshairPickEntity);
		}
	}

	private Frustum frustum(int face) {
		Frustum frustum = new Frustum(this.views[face], new Matrix4f().perspective(Mth.HALF_PI, 1.0F, 0.05F, this.farthest, false));
		frustum.prepare(this.eyes.x, this.eyes.y, this.eyes.z);
		return frustum;
	}

	void close() {
		this.lens.close();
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
