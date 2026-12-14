package shrinkbeyond.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.ViewportEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.depth.GapGenerator;
import shrinkbeyond.giant.SkyBodies;
import shrinkbeyond.size.TinySize;

/** The sky, the fog and the colours of the small worlds. */
public final class DepthEffects {
	private static final Vec3 BLACK = Vec3.ZERO;
	private static final Vec3 DUSTY = new Vec3(0.73, 0.56, 0.36);
	private static final Vec3 DEEP_RED = new Vec3(0.2, 0.015, 0.02);
	private static final Vec3 SOUP = new Vec3(0.17, 0.012, 0.02);
	private static final Vec3 WARM = new Vec3(0.79, 0.54, 0.27);
	private static final Vec3 VOID = new Vec3(0.045, 0.045, 0.052);
	private static final Vec3 PURPLE = new Vec3(0.11, 0.035, 0.15);
	private static final Vec3 NIGHT = new Vec3(0.02, 0.015, 0.06);
	private static final Vec3 LATHER = new Vec3(0.93, 0.86, 0.96);
	/** As bright as a white block gets. */
	private static final Vec3 WHITE = new Vec3(1.0, 1.0, 1.0);

	private static final float FAR_AWAY = 100000.0F;
	/** How much of the light of the night sky is the moon's. */
	private static final float MOONLIGHT = 0.78F;
	private static final Vector3f GLARE = new Vector3f(1.0F, 0.98F, 0.9F);

	private DepthEffects() {
	}

	public static void register() {
		ViewportEvent.ComputeFogColor.BUS.addListener(event -> {
			Vec3 colour = fogColour(event.getCamera());
			if (colour != null) {
				event.setRed((float) colour.x);
				event.setGreen((float) colour.y);
				event.setBlue((float) colour.z);
			}
		});
		ViewportEvent.RenderFog.BUS.addListener(event -> {
			FogData fog = event.getData();
			float[] distances = fogDistances(event.getCamera());
			if (distances != null) {
				fog.renderDistanceStart = distances[0];
				fog.renderDistanceEnd = distances[1];
				// The game has a second fog, as a ball around the player. Whichever is thicker counts.
				fog.environmentalStart = FAR_AWAY;
				fog.environmentalEnd = FAR_AWAY * 2.0F;
			} else if (event.getType() == FogType.LAVA || event.getType() == FogType.POWDER_SNOW) {
				// In there, someone tiny sees as many pixels far as someone big sees blocks.
				Entity entity = event.getCamera().entity();
				if (TinySize.isTiny(entity) && !entity.isSpectator()) {
					fog.environmentalStart *= (float) TinySize.TINY_SCALE;
					fog.environmentalEnd *= (float) TinySize.TINY_SCALE;
				}
			}
		});
		// The water among the microbes is red, not blue.
		ScreenCovers.hideWater(event -> depth() == Depth.MICROBES);
	}

	/** What shines by itself in the small worlds, like the dust in the gap. */
	static void drawGlow(Camera camera, float partialTick) {
		Minecraft client = Minecraft.getInstance();
		Depth depth = depth();
		if (depth == null) {
			return;
		}
		// Counted in a way that stays smooth after days of playing.
		double time = client.level.getGameTime() % 100000 + partialTick;
		Entity viewer = camera.entity();
		Vec3 movement = new Vec3(viewer.getX() - viewer.xOld, viewer.getY() - viewer.yOld, viewer.getZ() - viewer.zOld);
		Brush.tinted(1.0F, 1.0F, 1.0F, TravelView.progress(), () -> {
			Specks.draw(depth, camera, movement.length() > 8.0 ? Vec3.ZERO : movement, time);
			switch (depth) {
				case ATOMS -> Electrons.draw(camera.position(), time);
				case STRINGS -> Loops.strings(camera.position(), time);
				case FOAM -> Loops.bubbles(camera.position(), time);
				case WHITE -> HomeLight.draw(camera.position(), time);
				default -> {
				}
			}
		});
		if (depth == Depth.INSIDE) {
			HoopView.draw(camera, partialTick);
		}
	}

	/** Called when the game has worked out how bright everything is. */
	public static void light(LightmapRenderState light, float partialTick) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			return;
		}
		if (isInGap()) {
			// As dark as it was in the place above, except for what glows.
			Vector3f place = OldPlace.light().toVector3f();
			light.ambientColor = new Vector3f(light.ambientColor).mul(place);
			light.skyLightColor = new Vector3f(light.skyLightColor).mul(place);
		} else if (SkyBodies.hasSky(level)) {
			if (SkyBodies.isGone(true) || SkyBodies.isGone(false)) {
				// A night without the moon, or without the sun that lights it, is far darker. Caves stay as they are.
				float sun = Minecraft.getInstance().gameRenderer.mainCamera().attributeProbe().getValue(EnvironmentAttributes.SUN_ANGLE, partialTick);
				float night = Math.clamp(1.0F - (Mth.cos(sun * Mth.DEG_TO_RAD) * 2.0F + 0.2F), 0.0F, 1.0F);
				light.skyFactor *= 1.0F - MOONLIGHT * night;
			}
			// While the sun is on its way back up, it lights everything around. Open air gets the most of it.
			float glare = Homeward.glare(partialTick);
			if (glare > 0.0F) {
				light.skyFactor = Mth.lerp(0.9F * glare, light.skyFactor, 1.2F);
				light.skyLightColor = new Vector3f(light.skyLightColor).lerp(GLARE, 0.9F * glare);
			}
		}
	}

	@Nullable
	private static Depth depth() {
		Minecraft client = Minecraft.getInstance();
		return client.level == null ? null : Depth.of(client.level);
	}

	/** How deep the camera is in the gap between two pixels, from 0 to 1 within this many blocks. */
	static double gapDepth(Camera camera, double start, double blocks) {
		return Math.clamp((GapGenerator.SURFACE - start - camera.position().y) / blocks, 0.0, 1.0);
	}

	static boolean isInGap() {
		return depth() == Depth.GAP;
	}

	/** How much of the land far away looks like the place above the gap. */
	static float haze(Camera camera) {
		return isInGap() ? (float) (1.0 - gapDepth(camera, 4.0, 30.0)) : 0.0F;
	}

	@Nullable
	private static Vec3 fogColour(Camera camera) {
		Depth depth = depth();
		return depth == null ? null : switch (depth) {
			case GAP -> (OldPlace.isKnown() ? OldPlace.horizon() : DUSTY.multiply(OldPlace.light())).lerp(BLACK, gapDepth(camera, 4.0, 30.0)).lerp(DEEP_RED, gapDepth(camera, 130.0, 120.0));
			case MICROBES -> SOUP;
			case ATOMS -> WARM;
			case INSIDE -> VOID;
			case MARBLES -> PURPLE;
			case STRINGS -> NIGHT;
			case FOAM -> LATHER;
			case NUMBERS -> BLACK;
			case WHITE -> WHITE;
		};
	}

	@Nullable
	private static float[] fogDistances(Camera camera) {
		Depth depth = depth();
		if (depth == null || depth != Depth.MICROBES && camera.getFogType() != FogType.NONE) {
			return null;
		}
		return switch (depth) {
			case GAP -> {
				double inSight = Math.min(170.0, Minecraft.getInstance().options.getEffectiveRenderDistance() * 16.0 - 4.0);
				yield new float[] {(float) Mth.lerp(gapDepth(camera, 4.0, 40.0), inSight * 0.4, 0.0), (float) Mth.lerp(gapDepth(camera, 60.0, 60.0), inSight, Math.min(inSight, 90.0))};
			}
			case MICROBES -> new float[] {-6.0F, 62.0F};
			case ATOMS -> new float[] {8.0F, 92.0F};
			case INSIDE -> new float[] {20.0F, 80.0F};
			case MARBLES, FOAM -> new float[] {16.0F, 130.0F};
			case STRINGS -> new float[] {8.0F, 110.0F};
			case NUMBERS -> new float[] {4.0F, 90.0F};
			// White floor in white fog looks the same as no fog, but hides the flickering far away.
			case WHITE -> new float[] {12.0F, 32.0F};
		};
	}
}
