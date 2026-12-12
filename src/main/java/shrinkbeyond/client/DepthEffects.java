package shrinkbeyond.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.minecraftforge.client.event.RenderBlockScreenEffectEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.depth.GapGenerator;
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
	private static final Vec3 WHITE = new Vec3(0.98, 0.98, 0.98);

	private DepthEffects() {
	}

	public static void register(IEventBus modBus) {
		modBus.addListener((RegisterDimensionSpecialEffectsEvent event) -> {
			for (Depth depth : Depth.values()) {
				event.register(depth.level.location(), new Plain());
			}
			event.register(Depth.GAP.level.location(), new Plain() {
				@Override
				public boolean renderSky(ClientLevel level, int ticks, float partialTick, Camera camera, Matrix4f view, boolean isFoggy, Runnable setupFog) {
					if (OldPlace.isKnown()) {
						OldPlace.pictures().draw(view, (float) (1.0 - gapDepth(camera, 10.0, 110.0)), 1.0F);
					}
					return true;
				}

				@Override
				public void adjustLightmapColors(ClientLevel level, float partialTick, float skyDarken, float flicker, float skyLight, int blockLight, int sky, Vector3f colours) {
					// As dark as it was in the place above, except for what glows.
					Vec3 light = OldPlace.light();
					float glow = blockLight / 15.0F;
					colours.mul(Math.max((float) light.x, glow), Math.max((float) light.y, glow), Math.max((float) light.z, glow));
				}
			});
			event.register(Depth.ATOMS.level.location(), new Plain() {
				@Override
				public boolean renderSky(ClientLevel level, int ticks, float partialTick, Camera camera, Matrix4f view, boolean isFoggy, Runnable setupFog) {
					BlurrySky.draw(view, ticks + partialTick);
					return true;
				}
			});
		});
		MinecraftForge.EVENT_BUS.addListener((ViewportEvent.ComputeFogColor event) -> {
			Vec3 colour = fogColour(event.getCamera());
			if (colour != null) {
				event.setRed((float) colour.x);
				event.setGreen((float) colour.y);
				event.setBlue((float) colour.z);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((ViewportEvent.RenderFog event) -> {
			float[] distances = fogDistances(event.getCamera(), event.getMode() == FogRenderer.FogMode.FOG_SKY);
			if (distances != null) {
				event.setNearPlaneDistance(distances[0]);
				event.setFarPlaneDistance(distances[1]);
				event.setCanceled(true);
			} else if (event.getType() == FogType.LAVA || event.getType() == FogType.POWDER_SNOW) {
				// In there, someone tiny sees as many pixels far as someone big sees blocks.
				Entity entity = event.getCamera().getEntity();
				if (TinySize.isTiny(entity) && !entity.isSpectator()) {
					event.scaleNearPlaneDistance((float) TinySize.TINY_SCALE);
					event.scaleFarPlaneDistance((float) TinySize.TINY_SCALE);
					event.setCanceled(true);
				}
			}
		});
		MinecraftForge.EVENT_BUS.addListener((RenderLevelStageEvent event) -> {
			Depth depth = depth();
			if (depth != null && event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
				drawGlow(depth, event.getCamera(), event.getPartialTick());
			} else if (depth == Depth.INSIDE && event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER) {
				HoopView.draw(event);
			}
		});
		// The water among the microbes is red, not blue.
		MinecraftForge.EVENT_BUS.addListener((RenderBlockScreenEffectEvent event) -> {
			if (event.getOverlayType() == RenderBlockScreenEffectEvent.OverlayType.WATER && depth() == Depth.MICROBES) {
				event.setCanceled(true);
			}
		});
	}

	private static void drawGlow(Depth depth, Camera camera, float partialTick) {
		Minecraft client = Minecraft.getInstance();
		// Counted in a way that stays smooth after days of playing.
		double time = client.level.getGameTime() % 100000 + partialTick;
		Entity viewer = camera.getEntity();
		Vec3 movement = new Vec3(viewer.getX() - viewer.xOld, viewer.getY() - viewer.yOld, viewer.getZ() - viewer.zOld);
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, TravelView.progress());
		Specks.draw(depth, camera, movement.length() > 8.0 ? Vec3.ZERO : movement, time);
		switch (depth) {
			case ATOMS -> Electrons.draw(camera.getPosition(), time);
			case STRINGS -> Loops.strings(camera.getPosition(), time);
			case FOAM -> Loops.bubbles(camera.getPosition(), time);
			case WHITE -> HomeLight.draw(camera.getPosition(), time);
			default -> {
			}
		}
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
	}

	@Nullable
	private static Depth depth() {
		Minecraft client = Minecraft.getInstance();
		return client.level == null ? null : Depth.of(client.level);
	}

	/** How deep the camera is in the gap between two pixels, from 0 to 1 within this many blocks. */
	private static double gapDepth(Camera camera, double start, double blocks) {
		return Mth.clamp((GapGenerator.SURFACE - start - camera.getPosition().y) / blocks, 0.0, 1.0);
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
	private static float[] fogDistances(Camera camera, boolean sky) {
		Depth depth = depth();
		if (depth == null || depth != Depth.MICROBES && camera.getFluidInCamera() != FogType.NONE) {
			return null;
		}
		return switch (depth) {
			case GAP -> {
				double inSight = Math.min(170.0, Minecraft.getInstance().gameRenderer.getRenderDistance() - 4.0);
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

	/** No sun, moon or clouds. Everything further away disappears in the fog. */
	private static class Plain extends DimensionSpecialEffects {
		private Plain() {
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
	}
}
