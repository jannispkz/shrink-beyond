package shrinkbeyond.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.InBedChatScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FogRenderer;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderBlockScreenEffectEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import shrinkbeyond.config.Settings;
import shrinkbeyond.net.Network;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.giant.SkyBodies;

/** What only the player's own game does for giants: the bent world, the shaking, and the broken beds. */
public final class GiantClient {
	private static float shake;

	private GiantClient() {
	}

	public static void skyRising(double x, double y, double z, boolean sun) {
		Homeward.start(new Vec3(x, y, z), sun);
	}

	static void register() {
		GiantEars.register();
		GiantArrows.register();
		Homeward.register();
		MinecraftForge.EVENT_BUS.addListener((RenderLevelStageEvent event) -> {
			if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
				WorldBend.begin(event.getCamera());
				OrbitView.drawSpace(event.getCamera());
			} else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
				WorldBend.end();
			}
		});
		MinecraftForge.EVENT_BUS.addListener(GiantClient::shakeView);
		// The air gets thin up there, and what is left of the blue sky is a haze around the land.
		MinecraftForge.EVENT_BUS.addListener((ViewportEvent.ComputeFogColor event) -> {
			float dark = 1.0F - 0.93F * space();
			if (dark < 1.0F) {
				event.setRed(event.getRed() * dark);
				event.setGreen(event.getGreen() * dark);
				event.setBlue(event.getBlue() * dark);
			}
		});
		// To the biggest, the far end of the loaded land goes blue with all the air in between, like the haze past it.
		MinecraftForge.EVENT_BUS.addListener((ViewportEvent.RenderFog event) -> {
			if (event.getMode() == FogRenderer.FogMode.FOG_TERRAIN && event.getType() == FogType.NONE && GiantSize.isColossal(event.getCamera().getEntity())) {
				float space = space();
				float far = event.getFarPlaneDistance();
				// Behind the giant the camera is that much further from where the land ends.
				float back = (float) WorldBend.behind(event.getCamera().getPosition());
				event.setNearPlaneDistance(Mth.lerp(space, event.getNearPlaneDistance(), far * 0.7F + back));
				event.setFarPlaneDistance(far * Mth.lerp(space, 1.0F, 1.15F) + back);
				event.setCanceled(true);
				int haze = OrbitView.haze(1.0, OrbitView.daylight());
				float[] fog = RenderSystem.getShaderFogColor();
				RenderSystem.setShaderFogColor(
					Mth.lerp(space, fog[0], (haze >> 16 & 255) / 255.0F),
					Mth.lerp(space, fog[1], (haze >> 8 & 255) / 255.0F),
					Mth.lerp(space, fog[2], (haze & 255) / 255.0F));
			}
		});
		MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent.Post event) -> shake = shake < 0.02F ? 0.0F : shake * 0.8F);
		MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent.Post event) -> shove());
		MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
			shake = 0.0F;
			SkyBodies.forgetOnClient();
			Settings.setOnClient(Settings.DEFAULT);
			WorldBend.reset();
		});
		// A giant is only on the bed until it breaks, too short for the screen with the button to get up.
		MinecraftForge.EVENT_BUS.addListener((ScreenEvent.Opening event) -> {
			LocalPlayer player = Minecraft.getInstance().player;
			if (event.getNewScreen() instanceof InBedChatScreen && player != null && GiantSize.isGiant(player)) {
				event.setCanceled(true);
			}
		});
		// A giant's head goes right through roofs, which should not cover the screen.
		MinecraftForge.EVENT_BUS.addListener((RenderBlockScreenEffectEvent event) -> {
			if (event.getOverlayType() == RenderBlockScreenEffectEvent.OverlayType.BLOCK && GiantSize.isGiant(event.getPlayer())) {
				event.setCanceled(true);
			}
		});
	}

	/** How close the camera is to space, from 0 for everyone up to the size the game knows, to 1 for the biggest giants. */
	public static float space() {
		Entity giant = Minecraft.getInstance().getCameraEntity();
		return giant == null || !GiantSize.isColossal(giant) || !SkyBodies.hasSky(giant.level()) ? 0.0F
			: Mth.clamp((float) ((GiantSize.scaleOf(giant) - GiantSize.HUGE) / (GiantSize.COLOSSAL - GiantSize.HUGE)), 0.0F, 1.0F);
	}

	/** Only the player's own game knows that they are walking into something, and which way. */
	private static void shove() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || Minecraft.getInstance().isPaused() || !GiantSize.isHuge(player) || !player.horizontalCollision
			|| !player.onGround() && !player.isInWater()) {
			return;
		}
		float forward = player.input.forwardImpulse;
		float left = player.input.leftImpulse;
		if (forward == 0.0F && left == 0.0F) {
			return;
		}
		float sin = Mth.sin(player.getYRot() * Mth.DEG_TO_RAD);
		float cos = Mth.cos(player.getYRot() * Mth.DEG_TO_RAD);
		Network.sendToServer(new Network.Shove(left * cos - forward * sin, forward * cos + left * sin));
	}

	public static void stopEating() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null) {
			player.stopUsingItem();
			// Whoever still holds the button would start over right away, and be stopped again.
			Minecraft.getInstance().options.keyUse.setDown(false);
		}
	}

	public static void shake(float strength) {
		shake = Math.min(2.0F, shake + strength);
	}

	private static void shakeView(ViewportEvent.ComputeCameraAngles event) {
		if (shake > 0.0F) {
			// Turned down together with the other things that move the view around.
			double strength = shake * Minecraft.getInstance().options.screenEffectScale().get();
			double time = Util.getMillis() % 100000L / 1000.0;
			event.setPitch(event.getPitch() + (float) (Math.sin(time * 47.0) * strength * 1.8));
			event.setRoll(event.getRoll() + (float) (Math.sin(time * 31.0) * strength * 2.5));
		}
	}
}
