package shrinkbeyond.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.giant.FarSight;
import shrinkbeyond.giant.GlobeMap;
import shrinkbeyond.giant.Orbit;
import shrinkbeyond.giant.SkyBodies;
import shrinkbeyond.giant.Weightless;
import shrinkbeyond.net.Network;

/**
 * What a giant sees who outgrew the world: the planet as a ball under their feet, the stars, and the sun and moon close
 * enough to take. After the one jump they float away from it, with nothing to steer by.
 */
public final class OrbitView {
	private static final ResourceLocation GLOBE = ShrinkBeyond.id("globe");
	private static final ResourceLocation FAR_LAND = ShrinkBeyond.id("far_land");
	private static final ResourceLocation CLOUDS = ResourceLocation.withDefaultNamespace("textures/environment/clouds.png");
	private static final ResourceLocation SUN = ShrinkBeyond.id("textures/block/stolen_sun.png");
	private static final ResourceLocation MOON = ShrinkBeyond.id("textures/block/stolen_moon.png");
	/** Growing starts a moment after arriving, once the picture has taken the place of the world. */
	private static final int GROW_DELAY = 10;
	/** They float away as fast as they jumped at first, then slower and slower, but never stop. */
	private static final double SLOWEST_DRIFT = 0.012;
	private static final double DRIFT_LOSS = 0.985;
	private static final int HIT_TICKS = 8;
	/** Any faster and a server would think the player is cheating. */
	private static final double FASTEST_FALL = 6.0;
	/** Giants are fast, which makes the game show them more of the world at once. Up here that only goes away slowly. */
	private static final float WIDE_VIEW = 1.5F;
	private static final int NARROWING = 100;
	private static final float CLOUD_ALPHA = 125.0F;

	/** Directions from the middle of the planet, ring by ring from where the giant grew to the far side. */
	private static final int COLUMNS = 96;
	private static final int RINGS = 72;
	private static final Vector3f[][] DIRECTIONS = new Vector3f[RINGS + 1][COLUMNS + 1];
	private static final float[][][] PICTURE = new float[RINGS + 1][COLUMNS + 1][2];
	/** Where the clouds of each of the two wraps are for every spot of the planet: how far around, how far down, how much of them. */
	private static final double[][][] CLOUD_TURNS = new double[2][RINGS + 1][COLUMNS + 1];
	private static final float[][][] CLOUD_DOWN = new float[2][RINGS + 1][COLUMNS + 1];
	private static final float[][][] CLOUD_WEIGHT = new float[2][RINGS + 1][COLUMNS + 1];

	static {
		for (int ring = 0; ring <= RINGS; ring++) {
			for (int column = 0; column <= COLUMNS; column++) {
				double around = (double) (column % COLUMNS) / COLUMNS * Mth.TWO_PI;
				double down = (double) ring / RINGS * Math.PI;
				DIRECTIONS[ring][column] = new Vector3f((float) (Math.sin(down) * Math.sin(around)), (float) Math.cos(down), (float) (Math.sin(down) * Math.cos(around)));
				// The very bottom has no direction of its own on the picture.
				double shown = Math.min(down, Math.PI - 1.0E-4);
				GlobeMap.project(Math.sin(shown) * Math.sin(around), Math.cos(shown), Math.sin(shown) * Math.cos(around), PICTURE[ring][column]);

				Vector3f spot = DIRECTIONS[ring][column];
				// The sky is clear over the spot the giant jumped from, which is the first thing they look at.
				double clear = Mth.smoothstep(Mth.clamp((down - 0.35) / 0.6, 0.0, 1.0));
				// Each wrap only counts where it is not stretched out.
				double side = Mth.smoothstep(Mth.clamp((Math.abs(spot.y) - Math.abs(spot.x) + 0.3) / 0.6, 0.0, 1.0));
				for (int layer = 0; layer < 2; layer++) {
					CLOUD_TURNS[layer][ring][column] = (layer == 0 ? Math.atan2(spot.x, spot.z) : Math.atan2(spot.z, spot.y)) / Mth.TWO_PI;
					CLOUD_DOWN[layer][ring][column] = (float) (Math.acos(Mth.clamp(layer == 0 ? spot.y : spot.x, -1.0F, 1.0F)) / Math.PI) * 0.5F;
					CLOUD_WEIGHT[layer][ring][column] = (float) ((layer == 0 ? 1.0 - side : side) * clear);
				}
			}
		}
	}

	private static boolean painted;
	/** The middle of the picture of the far land, once one arrived. */
	@Nullable
	private static Vec3 farLandAt;
	/** The top of the planet, which is the spot the giant grew from. */
	private static Vec3 top = new Vec3(0.0, Orbit.FLOOR, 0.0);
	/** The radius of the planet in blocks of the real world. */
	private static double planet = 200.0;
	/** Which way the giant faced when they got here. The sun and the moon hang on either side of that. */
	private static float yaw;
	private static int mode = Network.Space.STANDING;
	/** Whether the giant came up from the world just now and is still growing. */
	private static boolean growing;
	/** Ticks since they could first see this place. */
	private static int here;
	/** When they started coming back down, by the clock the server keeps too, so that both agree on when they are there. */
	private static long landingSince;
	private static double drift;
	private static final long[] HIT_AT = {Long.MIN_VALUE / 2, Long.MIN_VALUE / 2};

	private OrbitView() {
	}

	static void register(IEventBus modBus) {
		BlackHoleView.register(modBus);
		modBus.addListener((RegisterDimensionSpecialEffectsEvent event) -> event.register(Orbit.LEVEL.location(), new Space()));
		MinecraftForge.EVENT_BUS.addListener((RenderLevelStageEvent event) -> {
			if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
				draw(event.getCamera(), event.getPartialTick());
			}
		});
		MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent.Post event) -> tick(Minecraft.getInstance()));
		// The player's own game moves dropped things as well, and has to leave them drifting too.
		MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent.Post event) -> {
			Minecraft client = Minecraft.getInstance();
			if (isInSpace(client) && !client.isPaused()) {
				client.level.entitiesForRendering().forEach(Weightless::keepGoing);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((InputEvent.InteractionKeyMappingTriggered event) -> {
			if (event.isAttack()) {
				punch(Minecraft.getInstance());
			}
		});
		// The planet is too small to walk on, and out in space there is nothing to push against.
		MinecraftForge.EVENT_BUS.addListener((MovementInputUpdateEvent event) -> {
			if (isInSpace(Minecraft.getInstance())) {
				Input input = event.getInput();
				input.forwardImpulse = 0.0F;
				input.leftImpulse = 0.0F;
				input.shiftKeyDown = false;
				// All that is left to do with legs is the one jump.
				input.jumping &= mode == Network.Space.STANDING && isGrown();
			}
		});
		// The view stays as wide as it was down in the world at first, and is that wide again by the time they are back.
		MinecraftForge.EVENT_BUS.addListener((ComputeFovModifierEvent event) -> {
			if (isInSpace(Minecraft.getInstance())) {
				double normal = mode == Network.Space.LANDING
					? 1.0 - landed(0.0F)
					: growing ? Mth.smoothstep(Math.min(1.0, (double) here / NARROWING)) : 1.0;
				event.setNewFovModifier((float) Mth.lerp(normal, WIDE_VIEW, event.getNewFovModifier()));
				// Falling into the black hole stretches everything.
				event.setNewFovModifier((float) Mth.lerp(BlackHoleView.pull(0.0F), event.getNewFovModifier(), WIDE_VIEW));
			}
		});
		MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
			painted = false;
			farLandAt = null;
			growing = false;
			mode = Network.Space.STANDING;
			BlackHoleView.reset();
			BlackHoleView.close();
		});
	}

	/**
	 * To the biggest giants, the world they still stand on already looks the way it will from out there: the stars are
	 * out by day, and the air is a thin blue rim around the land.
	 */
	static void drawSpace(Camera camera) {
		float space = GiantClient.space();
		if (space > 0.0F && !isInSpace(Minecraft.getInstance())) {
			Matrix4f view = new Matrix4f().rotation(camera.rotation().conjugate(new Quaternionf()));
			drawStars(view, space);
			drawHaze(camera, view, space);
		}
	}

	/**
	 * The loaded land stops short of where such a gentle curve takes it out of sight. What is in between is painted like
	 * the planet from space, with haze over it that gets thicker towards the horizon. The loaded land is drawn over both.
	 */
	private static void drawHaze(Camera camera, Matrix4f view, float shown) {
		Vec3 ball = WorldBend.planet();
		if (ball == null) {
			return;
		}
		Vec3 middle = ball.subtract(camera.getPosition());
		double radius = WorldBend.radius();
		if (middle.length() <= radius + 1.0) {
			return;
		}
		// A picture from somewhere else, from before a teleport, is no use.
		boolean land = farLandAt != null && farLandAt.subtract(ball.x, 0.0, ball.z).horizontalDistance() < FarSight.REPAINT * 2.0;
		if (land) {
			drawCap(view, ball, middle, radius, shown, true);
		}
		drawCap(view, ball, middle, radius, shown, false);
	}

	/** Only the part of the ball that can be seen from here, which ends at the horizon. */
	private static void drawCap(Matrix4f view, Vec3 ball, Vec3 middle, double radius, float shown, boolean land) {
		double horizon = Math.acos(radius / middle.length());
		Vector3f axis = middle.scale(-1.0).toVector3f().normalize();
		Vector3f side = new Vector3f(1.0F, 0.0F, 0.0F).orthogonalize(axis, new Vector3f()).normalize();
		Vector3f other = axis.cross(side, new Vector3f());
		float light = daylight();
		// The picture covers the ground under this many blocks each way from its middle.
		double across = 2.0 * Math.PI * FarSight.FAR_LAND;
		boolean painted = farLandAt != null && farLandAt.subtract(ball.x, 0.0, ball.z).horizontalDistance() < FarSight.REPAINT * 2.0;
		BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, land ? DefaultVertexFormat.POSITION_TEX_COLOR : DefaultVertexFormat.POSITION_COLOR);
		int rings = 32;
		for (int ring = 0; ring < rings; ring++) {
			for (int column = 0; column < COLUMNS; column++) {
				for (int corner = 0; corner < 4; corner++) {
					double down = horizon * (ring + (corner == 1 || corner == 2 ? 1 : 0)) / rings;
					double around = Mth.TWO_PI * ((column + (corner >= 2 ? 1 : 0)) % COLUMNS) / COLUMNS;
					Vector3f normal = new Vector3f(axis).mul((float) Math.cos(down))
						.add(new Vector3f(side).mul((float) (Math.sin(down) * Math.cos(around))))
						.add(new Vector3f(other).mul((float) (Math.sin(down) * Math.sin(around))));
					Vec3 spot = middle.add(normal.x * radius, normal.y * radius, normal.z * radius);
					buffer.addVertex(view, (float) spot.x, (float) spot.y, (float) spot.z);
					if (land) {
						// The flat spot of the world that the bend shows here.
						double flat = Math.sqrt(normal.x * normal.x + normal.z * normal.z);
						double out = flat < 1.0E-6 ? 0.0 : Math.acos(Mth.clamp(normal.y, -1.0F, 1.0F)) * radius / flat;
						int shade = (int) (255.0F * light);
						buffer.setUv((float) (0.5 + (ball.x + normal.x * out - farLandAt.x) / across), (float) (0.5 + (ball.z + normal.z * out - farLandAt.z) / across))
							.setColor(shade, shade, shade, (int) (255.0F * shown));
					} else {
						double facing = Math.max(0.0, -spot.normalize().dot(new Vec3(normal)));
						double deep = Mth.smoothstep(Mth.clamp(facing / 0.3, 0.0, 1.0));
						buffer.setColor(Glow.colour(haze(deep, light), shown * (painted ? Mth.lerp(deep, 0.8, 0.2) : 1.0)));
					}
				}
			}
		}
		RenderSystem.depthMask(false);
		RenderSystem.disableCull();
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		if (land) {
			RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
			RenderSystem.setShaderTexture(0, FAR_LAND);
		} else {
			RenderSystem.setShader(GameRenderer::getPositionColorShader);
		}
		BufferUploader.drawWithShader(buffer.buildOrThrow());
		RenderSystem.disableBlend();
		RenderSystem.enableCull();
		RenderSystem.depthMask(true);
	}

	/** From 0 for pale at the horizon to 1 for deep, as red, green and blue. */
	static int haze(double deep, float light) {
		int red = (int) (light * Mth.lerp(deep, 104.0, 78.0));
		int green = (int) (light * Mth.lerp(deep, 150.0, 112.0));
		int blue = (int) (light * Mth.lerp(deep, 200.0, 148.0));
		return red << 16 | green << 8 | blue;
	}

	/** How brightly the land down there is lit, from wherever the sun is in its sky. */
	static float daylight() {
		return light(new Vector3f(0.0F, 1.0F, 0.0F), toSun(), SkyBodies.isGone(true) ? 0.0F : 1.0F);
	}

	private static Vector3f toSun() {
		Minecraft client = Minecraft.getInstance();
		double day = client.level == null ? 0.0 : Mth.frac(client.level.getDayTime() / 24000.0 - 0.25);
		double angle = (day * 2.0 + 0.5 - Math.cos(day * Math.PI) / 2.0) / 3.0 * Mth.TWO_PI;
		return new Vector3f((float) -Math.sin(angle), (float) Math.cos(angle), 0.0F);
	}

	private static void drawRim(Camera camera, float partialTick) {
		Minecraft client = Minecraft.getInstance();
		float space = GiantClient.space();
		Vec3 ball = WorldBend.planet();
		if (space <= 0.0F || ball == null || client.level == null) {
			return;
		}
		// Lit from wherever the sun is in the sky down there.
		drawAir(ball.subtract(camera.getPosition()), WorldBend.radius() * 1.035, toSun(), SkyBodies.isGone(true) ? 0.0F : 1.0F, space, 0.7);
	}

	private static boolean isInSpace(Minecraft client) {
		return client.player != null && client.level != null && Orbit.isIn(client.level);
	}

	/** A new planet, with the spot the giant grew from on top. */
	public static void paint(byte[] packed) {
		load(GLOBE, packed);
		painted = true;
	}

	/** The land around a giant who is still on it, further out than what is loaded of it. */
	public static void farLand(Network.FarLand land) {
		load(FAR_LAND, land.picture());
		farLandAt = new Vec3(land.x(), 0.0, land.z());
	}

	private static void load(ResourceLocation name, byte[] packed) {
		byte[] picture = GlobeMap.unpack(packed);
		NativeImage image = new NativeImage(GlobeMap.SIZE, GlobeMap.SIZE, false);
		for (int row = 0; row < GlobeMap.SIZE; row++) {
			for (int column = 0; column < GlobeMap.SIZE; column++) {
				int index = (row * GlobeMap.SIZE + column) * 3;
				int colour = GlobeMap.grain((picture[index] & 255) << 16 | (picture[index + 1] & 255) << 8 | picture[index + 2] & 255, column, row);
				image.setPixelRGBA(column, row, 0xFF000000 | (colour & 255) << 16 | colour & 0xFF00 | colour >> 16 & 255);
			}
		}
		Minecraft.getInstance().getTextureManager().register(name, new DynamicTexture(image));
	}

	public static void blackHole(Network.Hole hole) {
		BlackHoleView.show(new Vec3(hole.x(), hole.y(), hole.z()), hole.pulling());
	}

	public static void update(Network.Space space) {
		if (space.mode() != Network.Space.DRIFTING) {
			BlackHoleView.reset();
		}
		top = new Vec3(space.x(), Orbit.FLOOR, space.z());
		planet = space.radius();
		yaw = space.yaw();
		if (space.arriving()) {
			growing = true;
			here = 0;
		}
		if (space.mode() != mode) {
			Minecraft client = Minecraft.getInstance();
			landingSince = client.level == null ? 0 : client.level.getGameTime();
			LocalPlayer player = client.player;
			// They keep going the way the jump sent them.
			drift = player == null ? SLOWEST_DRIFT : Math.max(0.08, player.getDeltaMovement().y);
		}
		mode = space.mode();
	}

	/** Whether the giant is as big as it gets, so that the one jump is theirs to take. */
	private static boolean isGrown() {
		return !growing || here > GROW_DELAY + Orbit.GROW_TICKS;
	}

	/** How many times normal size the giant is right now. The planet looks that much smaller. */
	private static double scale(float partialTick) {
		double grown = 1.0;
		if (mode == Network.Space.LANDING) {
			grown = 1.0 - Mth.smoothstep(landed(partialTick));
		} else if (growing) {
			grown = TravelView.isWaiting() ? 0.0 : Mth.smoothstep(Mth.clamp((here + partialTick - GROW_DELAY) / Orbit.GROW_TICKS, 0.0, 1.0));
		}
		return GiantSize.COLOSSAL * Math.pow(Orbit.SCALE / GiantSize.COLOSSAL, grown);
	}

	/** How far along the way back down they are, from 0 to 1. */
	private static double landed(float partialTick) {
		Minecraft client = Minecraft.getInstance();
		return client.level == null ? 1.0 : Mth.clamp((client.level.getGameTime() - landingSince + partialTick) / Orbit.SHRINK_TICKS, 0.0, 1.0);
	}

	private static void tick(Minecraft client) {
		LocalPlayer player = client.player;
		// Gone for good once they are out of space again.
		if (client.level != null && !Orbit.isIn(client.level)) {
			BlackHoleView.reset();
		}
		if (!isInSpace(client) || TravelView.isWaiting() || client.isPaused()) {
			return;
		}
		here++;
		if (mode == Network.Space.LANDING) {
			// Pulled back down to where they stood, slower the closer they get.
			player.getAbilities().flying = true;
			Vec3 way = top.subtract(player.position());
			double step = Mth.clamp(way.length() * 0.14, 0.2, FASTEST_FALL);
			player.setDeltaMovement(way.length() <= step ? way : way.normalize().scale(step));
		} else if (mode == Network.Space.DRIFTING) {
			// Nothing holds them, and nothing stops them.
			player.getAbilities().flying = true;
			drift = Math.max(SLOWEST_DRIFT, drift * DRIFT_LOSS);
			player.setDeltaMovement(0.0, drift, 0.0);
			BlackHoleView.tick(player);
		}
	}

	private static void punch(Minecraft client) {
		LocalPlayer player = client.player;
		if (!isInSpace(client) || mode == Network.Space.LANDING || !isGrown()) {
			return;
		}
		for (boolean sun : new boolean[] {true, false}) {
			Vec3 body = Orbit.bodySpot(top, yaw, sun);
			if (!SkyBodies.isGone(sun) && Orbit.isInReach(player.getEyePosition(), player.getViewVector(1.0F), body, sun)) {
				Network.sendToServer(new Network.Punch(sun));
				HIT_AT[sun ? 0 : 1] = client.level.getGameTime();
				return;
			}
		}
	}

	private static void draw(Camera camera, float partialTick) {
		Minecraft client = Minecraft.getInstance();
		if (!isInSpace(client)) {
			drawRim(camera, partialTick);
			return;
		}
		if (BlackHoleView.hasSwallowed()) {
			return;
		}
		// The world the giant just left is still in view at first, and the picture of it takes its place bit by bit.
		float shown = TravelView.isActive() ? (float) Mth.smoothstep(TravelView.progress()) : 1.0F;
		double scale = scale(partialTick);
		double radius = planet / scale;
		// The sun and the moon are as far away and as big as ever. It is the giant who grows towards them.
		double further = Orbit.SCALE / scale;
		Vec3 middle = Orbit.middle(top.x, top.z, radius);
		Vector3f toSun = Orbit.bodySpot(top, yaw, true).subtract(top).toVector3f().normalize();
		Vec3 offset = middle.subtract(camera.getPosition());
		// A planet without its sun is a dark place.
		float day = SkyBodies.isGone(true) ? 0.0F : 1.0F;
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		drawSurface(offset, radius, toSun, day, shown, middle);
		drawClouds(offset, radius * 1.08, toSun, day, shown, (client.level.getGameTime() % 24000 + partialTick) / 24000.0F);
		drawAir(offset, radius * 1.07, toSun, day, shown, 1.0);
		// The real sun and moon are still in the old pictures at first.
		if (shown > 0.5F) {
			float time = client.level.getGameTime() % 24000 + partialTick;
			for (boolean sun : new boolean[] {true, false}) {
				if (!SkyBodies.isGone(sun)) {
					double since = client.level.getGameTime() - HIT_AT[sun ? 0 : 1] + partialTick;
					Vec3 spot = top.add(Orbit.bodySpot(top, yaw, sun).subtract(top).scale(further));
					// The moon only shines while there is a sun to light it.
					float lit = sun || !SkyBodies.isGone(true) ? 1.0F : 0.12F;
					drawBody(sun, spot.subtract(camera.getPosition()), (float) (Orbit.bodyWidth(sun) * further), time, since, lit);
				}
			}
		}
		BlackHoleView.draw(camera, partialTick);
	}

	private static float light(Vector3f normal, Vector3f toSun, float day) {
		float facing = Mth.clamp(normal.dot(toSun) * 1.4F + 0.35F, 0.0F, 1.0F);
		return 0.2F + 0.8F * facing * day;
	}

	private static void drawSurface(Vec3 middle, double radius, Vector3f toSun, float day, float shown, Vec3 planetAt) {
		// Plain for the moment it takes the picture to arrive.
		BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, painted ? DefaultVertexFormat.POSITION_TEX_COLOR : DefaultVertexFormat.POSITION_COLOR);
		for (int ring = 0; ring < RINGS; ring++) {
			for (int column = 0; column < COLUMNS; column++) {
				surface(buffer, middle, radius, toSun, day, shown, planetAt, ring, column);
				surface(buffer, middle, radius, toSun, day, shown, planetAt, ring + 1, column);
				surface(buffer, middle, radius, toSun, day, shown, planetAt, ring + 1, column + 1);
				surface(buffer, middle, radius, toSun, day, shown, planetAt, ring, column + 1);
			}
		}
		RenderSystem.enableDepthTest();
		RenderSystem.depthMask(true);
		if (shown < 1.0F) {
			RenderSystem.enableBlend();
			RenderSystem.defaultBlendFunc();
		} else {
			RenderSystem.disableBlend();
		}
		RenderSystem.disableCull();
		if (painted) {
			RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
			RenderSystem.setShaderTexture(0, GLOBE);
		} else {
			RenderSystem.setShader(GameRenderer::getPositionColorShader);
		}
		BufferUploader.drawWithShader(buffer.buildOrThrow());
		RenderSystem.disableBlend();
		RenderSystem.enableCull();
	}

	private static void surface(BufferBuilder buffer, Vec3 middle, double radius, Vector3f toSun, float day, float shown, Vec3 planetAt, int ring, int column) {
		Vector3f normal = DIRECTIONS[ring][column];
		int shade = (int) (255.0F * light(normal, toSun, day));
		int alpha = (int) (255.0F * shown);
		// The side that faces a black hole is lit orange.
		float warm = BlackHoleView.warmth(normal, planetAt);
		int red = Math.min(255, shade + (int) (170.0F * warm));
		int green = Math.min(255, (int) (shade * (1.0F - 0.2F * warm)) + (int) (60.0F * warm));
		int blue = (int) (shade * (1.0F - 0.5F * warm));
		buffer.addVertex((float) (middle.x + normal.x * radius), (float) (middle.y + normal.y * radius), (float) (middle.z + normal.z * radius));
		if (painted) {
			buffer.setUv(PICTURE[ring][column][0], PICTURE[ring][column][1]).setColor(red, green, blue, alpha);
		} else {
			buffer.setColor(red * 70 / 255, green * 130 / 255, blue * 90 / 255, alpha);
		}
	}

	/**
	 * The game's own clouds, wrapped around the planet and drifting slowly. A flat picture wrapped around a ball is
	 * stretched without end at two spots, so there are two wraps, one around the top and one around the side, and each
	 * only counts where the other is stretched.
	 */
	private static void drawClouds(Vec3 middle, double radius, Vector3f toSun, float day, float alpha, float time) {
		BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
		for (int layer = 0; layer < 2; layer++) {
			for (int ring = 0; ring < RINGS; ring++) {
				for (int column = 0; column < COLUMNS; column++) {
					double first = CLOUD_TURNS[layer][ring][column];
					cloud(buffer, middle, radius, toSun, day, alpha, time, layer, ring, column, first);
					cloud(buffer, middle, radius, toSun, day, alpha, time, layer, ring + 1, column, first);
					cloud(buffer, middle, radius, toSun, day, alpha, time, layer, ring + 1, column + 1, first);
					cloud(buffer, middle, radius, toSun, day, alpha, time, layer, ring, column + 1, first);
				}
			}
		}
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		RenderSystem.depthMask(false);
		RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
		RenderSystem.setShaderTexture(0, CLOUDS);
		BufferUploader.drawWithShader(buffer.buildOrThrow());
		RenderSystem.depthMask(true);
		RenderSystem.disableBlend();
	}

	private static void cloud(
		BufferBuilder buffer, Vec3 middle, double radius, Vector3f toSun, float day, float alpha, float time, int layer, int ring, int column, double first
	) {
		Vector3f normal = DIRECTIONS[ring][column];
		// The picture repeats, so the corners of one piece can sit on both sides of where the wrap starts.
		double turns = CLOUD_TURNS[layer][ring][column];
		turns -= Math.rint(turns - first);
		int shade = (int) (255.0F * light(normal, toSun, day));
		buffer.addVertex((float) (middle.x + normal.x * radius), (float) (middle.y + normal.y * radius), (float) (middle.z + normal.z * radius))
			.setUv((float) (turns + time + layer * 0.37), CLOUD_DOWN[layer][ring][column] + layer * 0.21F)
			.setColor(shade, shade, shade, (int) (CLOUD_ALPHA * alpha * CLOUD_WEIGHT[layer][ring][column]));
	}

	/** A blue rim where the planet is seen from the side. */
	/** @param edge how far out the glow starts to fade away again, up to 1 for not before the very edge */
	private static void drawAir(Vec3 middle, double radius, Vector3f toSun, float day, float shown, double edge) {
		Glow.draw(true, false, buffer -> {
			for (int ring = 0; ring < RINGS; ring++) {
				for (int column = 0; column < COLUMNS; column++) {
					air(buffer, middle, radius, toSun, day, shown, edge, ring, column);
					air(buffer, middle, radius, toSun, day, shown, edge, ring + 1, column);
					air(buffer, middle, radius, toSun, day, shown, edge, ring + 1, column + 1);
					air(buffer, middle, radius, toSun, day, shown, edge, ring, column + 1);
				}
			}
		});
	}

	private static void air(BufferBuilder buffer, Vec3 middle, double radius, Vector3f toSun, float day, float shown, double edge, int ring, int column) {
		Vector3f normal = DIRECTIONS[ring][column];
		Vec3 spot = middle.add(normal.x * radius, normal.y * radius, normal.z * radius);
		double sideways = 1.0 - Math.abs(spot.normalize().dot(new Vec3(normal)));
		double glow = Math.pow(sideways, 3.0) * (edge >= 1.0 ? 1.0 : 1.0 - Mth.smoothstep(Mth.clamp((sideways - edge) / (1.0 - edge), 0.0, 1.0)));
		Glow.corner(buffer, spot, Glow.colour(0x5FA8FF, glow * light(normal, toSun, day) * 0.8 * shown));
	}

	/** A spinning block with a glow around it. */
	private static void drawBody(boolean sun, Vec3 centre, float width, float time, double sinceHit, float lit) {
		if (sinceHit < HIT_TICKS) {
			double shake = 0.3 * width * (1.0 - sinceHit / HIT_TICKS);
			centre = centre.add(Math.sin(sinceHit * 7.0) * shake, Math.sin(sinceHit * 11.0) * shake, 0.0);
		}
		float half = width / 2.0F;
		Quaternionf spin = new Quaternionf().rotationY(time * 0.006F).rotateZ(sun ? 0.12F : -0.2F);
		BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
		Vector3f[] axes = {new Vector3f(1, 0, 0), new Vector3f(0, 1, 0), new Vector3f(0, 0, 1)};
		for (int axis = 0; axis < 3; axis++) {
			for (int side = -1; side <= 1; side += 2) {
				Vector3f ahead = new Vector3f(axes[axis]).mul(side);
				Vector3f right = new Vector3f(axes[(axis + 1) % 3]);
				Vector3f up = new Vector3f(axes[(axis + 2) % 3]);
				// A little darker on some sides, or it would look like a flat square.
				int shade = (int) (lit * (axis == 1 ? 255 : axis == 0 ? 232 : 214));
				for (int corner = 0; corner < 4; corner++) {
					int across = corner == 0 || corner == 3 ? -1 : 1;
					int along = corner < 2 ? -1 : 1;
					Vector3f spot = new Vector3f(ahead).add(new Vector3f(right).mul(across)).add(new Vector3f(up).mul(along)).mul(half);
					spin.transform(spot);
					buffer.addVertex((float) centre.x + spot.x, (float) centre.y + spot.y, (float) centre.z + spot.z)
						.setUv(across < 0 ? 0.0F : 1.0F, along < 0 ? 0.0F : 1.0F)
						.setColor(shade, shade, shade, 255);
				}
			}
		}
		RenderSystem.enableDepthTest();
		RenderSystem.depthMask(true);
		RenderSystem.disableBlend();
		RenderSystem.disableCull();
		RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
		RenderSystem.setShaderTexture(0, sun ? SUN : MOON);
		BufferUploader.drawWithShader(buffer.buildOrThrow());
		RenderSystem.enableCull();
		halo(centre, half, sun ? half * 3.2 : half * 2.0, sun ? 0xFFA428 : 0x9DB4E8, (sun ? 0.55 : 0.25) * lit * lit);
	}

	private static void halo(Vec3 centre, double inner, double outer, int colour, double strength) {
		Vec3 right = centre.cross(new Vec3(0.0, 1.0, 0.0)).normalize();
		Vec3 up = right.cross(centre).normalize();
		Glow.draw(true, false, buffer -> {
			for (int i = 0; i < 48; i++) {
				double angle = i * Math.PI / 24.0;
				double next = (i + 1) * Math.PI / 24.0;
				Vec3 first = right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
				Vec3 second = right.scale(Math.cos(next)).add(up.scale(Math.sin(next)));
				Glow.corner(buffer, centre.add(first.scale(inner)), Glow.colour(colour, strength));
				Glow.corner(buffer, centre.add(second.scale(inner)), Glow.colour(colour, strength));
				Glow.corner(buffer, centre.add(second.scale(outer)), Glow.colour(colour, 0.0));
				Glow.corner(buffer, centre.add(first.scale(outer)), Glow.colour(colour, 0.0));
			}
		});
	}

	/** Black, full of stars, with a faint band of the milky way across. */
	private static void drawStars(Matrix4f view, float brightness) {
		BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
		RandomSource random = RandomSource.create(41);
		Quaternionf tilt = new Quaternionf().rotationXYZ(1.1F, 0.4F, 0.3F);
		for (int i = 0; i < 4200; i++) {
			boolean band = i >= 1500;
			Vector3f direction;
			if (band) {
				double around = random.nextDouble() * Mth.TWO_PI;
				direction = new Vector3f((float) Math.cos(around), (float) (random.nextGaussian() * 0.09), (float) Math.sin(around)).normalize();
				tilt.transform(direction);
			} else {
				direction = new Vector3f((float) random.nextGaussian(), (float) random.nextGaussian(), (float) random.nextGaussian()).normalize();
			}
			float size = band ? 0.07F : 0.08F + 0.22F * (float) Math.pow(random.nextDouble(), 3.0);
			double bright = band ? 0.12 + random.nextDouble() * 0.2 : 0.35 + random.nextDouble() * 0.65;
			int tint = random.nextInt(6) == 0 ? 0xFFD9B0 : random.nextInt(5) == 0 ? 0xB8CCFF : 0xFFFFFF;
			Vector3f right = direction.orthogonalize(new Vector3f(0.0F, 1.0F, 0.0F), new Vector3f()).normalize();
			Vector3f up = direction.cross(right, new Vector3f()).mul(size);
			right.mul(size);
			Vector3f centre = new Vector3f(direction).mul(90.0F);
			int colour = Glow.colour(tint, bright * brightness);
			buffer.addVertex(view, centre.x - right.x - up.x, centre.y - right.y - up.y, centre.z - right.z - up.z).setColor(colour);
			buffer.addVertex(view, centre.x + right.x - up.x, centre.y + right.y - up.y, centre.z + right.z - up.z).setColor(colour);
			buffer.addVertex(view, centre.x + right.x + up.x, centre.y + right.y + up.y, centre.z + right.z + up.z).setColor(colour);
			buffer.addVertex(view, centre.x - right.x + up.x, centre.y - right.y + up.y, centre.z - right.z + up.z).setColor(colour);
		}
		RenderSystem.depthMask(false);
		RenderSystem.disableCull();
		RenderSystem.enableBlend();
		RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
		RenderSystem.setShader(GameRenderer::getPositionColorShader);
		BufferUploader.drawWithShader(buffer.buildOrThrow());
		RenderSystem.defaultBlendFunc();
		RenderSystem.disableBlend();
		RenderSystem.enableCull();
		RenderSystem.depthMask(true);
	}

	private static final class Space extends DimensionSpecialEffects {
		private Space() {
			super(Float.NaN, false, SkyType.NONE, false, false);
		}

		@Override
		public Vec3 getBrightnessDependentFogColor(Vec3 colour, float brightness) {
			return colour;
		}

		@Override
		public boolean isFoggyAt(int x, int z) {
			return false;
		}

		@Override
		public boolean renderSky(ClientLevel level, int ticks, float partialTick, Camera camera, Matrix4f view, boolean isFoggy, Runnable setupFog) {
			if (!BlackHoleView.hasSwallowed()) {
				drawStars(view, 1.0F);
				BlackHoleView.drawSky(camera, view, partialTick);
			}
			return true;
		}
	}
}
