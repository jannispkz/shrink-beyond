package shrinkbeyond.client;

import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.InBedChatScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import org.joml.Vector4f;
import shrinkbeyond.config.Settings;
import shrinkbeyond.net.Network;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.giant.SkyBodies;

/** What only the player's own game does for giants: the bent world, the shaking, and the broken beds. */
public final class GiantClient {
	private static final float FAR_AWAY = 100000.0F;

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
		ViewportEvent.ComputeCameraAngles.BUS.addListener(GiantClient::shakeView);
		// The air gets thin up there, and what is left of the blue sky is a haze around the land.
		ViewportEvent.ComputeFogColor.BUS.addListener(event -> {
			float dark = 1.0F - 0.93F * space();
			if (dark < 1.0F) {
				event.setRed(event.getRed() * dark);
				event.setGreen(event.getGreen() * dark);
				event.setBlue(event.getBlue() * dark);
			}
		});
		// To the biggest, the far end of the loaded land goes blue with all the air in between, like the haze past it.
		ViewportEvent.RenderFog.BUS.addListener(event -> {
			Entity giant = event.getCamera().entity();
			if (event.getType() == FogType.ATMOSPHERIC && giant != null && GiantSize.isColossal(giant)) {
				float space = space();
				FogData fog = event.getData();
				float far = fog.renderDistanceEnd;
				// Behind the giant the camera is that much further from where the land ends.
				float back = (float) WorldBend.behind(event.getCamera().position());
				fog.renderDistanceStart = Mth.lerp(space, fog.renderDistanceStart, far * 0.7F + back);
				fog.renderDistanceEnd = far * Mth.lerp(space, 1.0F, 1.15F) + back;
				// They look down on the clouds, from high above all the haze. Only blindness reaches them up there.
				if (!(giant instanceof LivingEntity living && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS)))) {
					fog.environmentalStart += space * FAR_AWAY;
					fog.environmentalEnd += space * FAR_AWAY;
					fog.cloudEnd += space * FAR_AWAY;
				}
			}
		});
		TickEvent.ClientTickEvent.Post.BUS.addListener(event -> shake = shake < 0.02F ? 0.0F : shake * 0.8F);
		TickEvent.ClientTickEvent.Post.BUS.addListener(event -> shove());
		ClientPlayerNetworkEvent.LoggingOut.BUS.addListener(event -> {
			shake = 0.0F;
			SkyBodies.forgetOnClient();
			Settings.setOnClient(Settings.DEFAULT);
			WorldBend.reset();
		});
		// A giant is only on the bed until it breaks, too short for the screen with the button to get up.
		ScreenEvent.Opening.BUS.addListener(event -> {
			LocalPlayer player = Minecraft.getInstance().player;
			if (event.getNewScreen() instanceof InBedChatScreen && player != null && GiantSize.isGiant(player)) {
				return true;
			}
			return false;
		});
		// A giant's head goes right through roofs, which should not cover the screen.
		ScreenCovers.hideBlock(event -> GiantSize.isGiant(event.getPlayer()));
	}

	/** How close the camera is to space, from 0 for everyone up to the size the game knows, to 1 for the biggest giants. */
	public static float space() {
		Entity giant = Minecraft.getInstance().getCameraEntity();
		return giant == null || !GiantSize.isColossal(giant) || !SkyBodies.hasSky(giant.level()) ? 0.0F
			: Math.clamp((float) ((GiantSize.scaleOf(giant) - GiantSize.HUGE) / (GiantSize.COLOSSAL - GiantSize.HUGE)), 0.0F, 1.0F);
	}

	/** The colour that far land fades into, which is not that of the dark sky above it. */
	public static Vector4f haze(Vector4f sky) {
		int haze = OrbitView.haze(1.0, OrbitView.daylight());
		return sky.lerp(new Vector4f((haze >> 16 & 255) / 255.0F, (haze >> 8 & 255) / 255.0F, (haze & 255) / 255.0F, 1.0F), space(), new Vector4f());
	}

	/** Only the player's own game knows that they are walking into something, and which way. */
	private static void shove() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || Minecraft.getInstance().isPaused() || !GiantSize.isHuge(player) || !player.horizontalCollision
			|| !player.onGround() && !player.isInWater()) {
			return;
		}
		float forward = player.input.getMoveVector().y;
		float left = player.input.getMoveVector().x;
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
		if (shake > 0.0F && !Panorama.isPhotographing()) {
			// Turned down together with the other things that move the view around.
			double strength = shake * Minecraft.getInstance().options.screenEffectScale().get();
			double time = Util.getMillis() % 100000L / 1000.0;
			event.setPitch(event.getPitch() + (float) (Math.sin(time * 47.0) * strength * 1.8));
			event.setRoll(event.getRoll() + (float) (Math.sin(time * 31.0) * strength * 2.5));
		}
	}
}
