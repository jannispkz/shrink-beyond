package shrinkbeyond.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.net.Network;

/**
 * Inside a spongy ball there is nothing to see, unless you close your eyes. Then a faint yellow hoop slowly comes closer,
 * and you have to float through its middle.
 */
public final class HoopView {
	private static final int EYELID_TICKS = 12;
	private static final double START = 46.0;
	private static final double SPEED = 0.15;
	private static final double RADIUS = 3.0;
	private static final double INNER_RADIUS = 2.5;
	private static final double WANDER = 5.5;
	private static final int SEGMENTS = 56;
	private static final int REST_TICKS = 100;

	/** How far the eyes are closed, from 0 to {@link #EYELID_TICKS}. */
	private static int closed;
	private static int lastClosed;
	private static int timeInside;
	/** A moment to enjoy the trophy before the next hoop. */
	private static int rest;
	private static int age;
	@Nullable
	private static Hoop hoop;
	private static double lastY;

	/** @param facing the way the hoop moves */
	private record Hoop(Vec3 start, Vec3 facing, double phase) {
		Vec3 at(double age) {
			Vec3 side = this.facing.cross(new Vec3(0.0, 1.0, 0.0)).normalize();
			double wander = Math.min(1.0, age / 40.0) * WANDER;
			return this.start.add(this.facing.scale(age * SPEED))
				.add(side.scale(Math.sin(age * 0.021 + this.phase) * wander))
				.add(0.0, Math.cos(age * 0.017 + this.phase * 2.0) * wander * 0.6, 0.0);
		}
	}

	private HoopView() {
	}

	public static boolean hidesHand() {
		return closed > 0;
	}

	static void tick(Minecraft client) {
		LocalPlayer player = client.player;
		lastClosed = closed;
		if (player == null || Depth.of(player.level()) != Depth.INSIDE) {
			closed = 0;
			hoop = null;
			timeInside = 0;
			return;
		}
		timeInside++;
		drift(player, client.options);
		if (hoop != null && Math.abs(player.getY() - lastY) > 32.0) {
			hoop = new Hoop(hoop.start.add(0.0, player.getY() - lastY, 0.0), hoop.facing, hoop.phase);
		}
		lastY = player.getY();

		boolean closing = client.options.keyShift.isDown() && client.screen == null;
		closed = Mth.clamp(closed + (closing ? 1 : -2), 0, EYELID_TICKS);
		rest = Math.max(0, rest - 1);
		if (closed == EYELID_TICKS && hoop == null && rest == 0) {
			appear(player);
		} else if (closed == 0) {
			hoop = null;
		}
		if (hoop != null) {
			approach(player, hoop);
		}
	}

	/** You move wherever you look, but it gets harder and harder. */
	private static void drift(LocalPlayer player, Options options) {
		double strength = 0.01 * Mth.clampedLerp(1.0, 0.45, timeInside / 1800.0);
		double ahead = (options.keyUp.isDown() ? 1.0 : 0.0) - (options.keyDown.isDown() ? 1.0 : 0.0);
		double left = (options.keyLeft.isDown() ? 1.0 : 0.0) - (options.keyRight.isDown() ? 1.0 : 0.0);
		Vec3 look = player.getLookAngle();
		Vec3 sideways = new Vec3(look.z, 0.0, -look.x).normalize();
		player.setDeltaMovement(player.getDeltaMovement().multiply(1.0, 0.93, 1.0).add(look.scale(ahead * strength)).add(sideways.scale(left * strength)));
	}

	private static void appear(LocalPlayer player) {
		Vec3 ahead = player.getLookAngle().multiply(1.0, 0.4, 1.0).normalize();
		age = 0;
		hoop = new Hoop(player.getEyePosition().add(ahead.scale(START)), ahead.scale(-1.0), player.getRandom().nextDouble() * Mth.TWO_PI);
		player.playSound(SoundEvents.BEACON_AMBIENT, 0.6F, 0.6F);
	}

	private static void approach(LocalPlayer player, Hoop hoop) {
		double before = player.getEyePosition(0.0F).subtract(hoop.at(age)).dot(hoop.facing);
		age++;
		Vec3 offset = player.getEyePosition().subtract(hoop.at(age));
		double after = offset.dot(hoop.facing);
		if (before <= 0.0 || after > 0.0) {
			return;
		}
		HoopView.hoop = null;
		rest = REST_TICKS;
		if (offset.subtract(hoop.facing.scale(after)).length() < INNER_RADIUS) {
			Network.sendToServer(new Network.ThroughHoop());
		} else {
			player.displayClientMessage(Component.translatable("message.shrinkbeyond.missed_hoop", Component.keybind("key.forward")), true);
			player.playSound(SoundEvents.BEACON_DEACTIVATE, 0.5F, 0.8F);
		}
	}

	static void draw(RenderLevelStageEvent event) {
		float shut = Mth.lerp(event.getPartialTick(), lastClosed, closed) / EYELID_TICKS;
		if (shut <= 0.0F) {
			return;
		}
		Camera camera = event.getCamera();
		Vec3 look = new Vec3(camera.getLookVector());
		Vec3 up = new Vec3(camera.getUpVector());
		Vec3 left = new Vec3(camera.getLeftVector());
		// How far up and to the side the edges of the screen are, one block in front of the camera.
		double height = 1.05 / RenderSystem.getProjectionMatrix().m11();
		double width = 1.05 / RenderSystem.getProjectionMatrix().m00();
		Glow.draw(false, true, buffer -> {
			for (int side = -1; side <= 1; side += 2) {
				eyelid(buffer, look, up.scale(side * height), left.scale(width), Mth.smoothstep(shut));
			}
		});
		Hoop hoop = HoopView.hoop;
		if (hoop != null) {
			double now = age + event.getPartialTick();
			Vec3 centre = hoop.at(now).subtract(camera.getPosition());
			double brightness = Mth.clamp(now / 60.0, 0.0, 1.0) * Mth.clampedLerp(1.0, 0.25, centre.length() / START) * Math.max(0.0, shut * 2.0 - 1.0);
			Glow.draw(true, true, buffer -> ring(buffer, centre, hoop.facing, brightness));
		}
	}

	private static void eyelid(BufferBuilder buffer, Vec3 look, Vec3 up, Vec3 left, double shut) {
		int steps = 16;
		for (int i = 0; i < steps; i++) {
			double from = i * 2.0 / steps - 1.0;
			double to = (i + 1) * 2.0 / steps - 1.0;
			Vec3 outerFrom = look.add(left.scale(from)).add(up.scale(1.1));
			Vec3 outerTo = look.add(left.scale(to)).add(up.scale(1.1));
			Glow.corner(buffer, outerFrom, 0xFF000000);
			Glow.corner(buffer, outerTo, 0xFF000000);
			Glow.corner(buffer, look.add(left.scale(to)).add(up.scale(edge(to, shut))), 0xFF000000);
			Glow.corner(buffer, look.add(left.scale(from)).add(up.scale(edge(from, shut))), 0xFF000000);
		}
	}

	private static double edge(double across, double shut) {
		return Mth.lerp(shut, 1.3 - 0.5 * across * across, -0.02);
	}

	/** A thin bright ring with a soft glow around it. */
	private static void ring(BufferBuilder buffer, Vec3 centre, Vec3 facing, double brightness) {
		Vec3 across = facing.cross(new Vec3(0.0, 1.0, 0.0)).normalize();
		Vec3 along = facing.cross(across);
		double[][] layers = {{0.1, 1.0}, {0.28, 0.35}, {0.7, 0.16}, {1.5, 0.08}};
		for (int i = 0; i < SEGMENTS; i++) {
			Vec3 from = direction(across, along, i);
			Vec3 to = direction(across, along, i + 1);
			for (double[] layer : layers) {
				int bright = Glow.colour(layer[0] < 0.2 ? 0xFFF2A8 : 0xFFC62E, brightness * layer[1]);
				for (int side = -1; side <= 1; side += 2) {
					double edge = RADIUS + side * layer[0];
					Glow.corner(buffer, centre.add(from.scale(RADIUS)), bright);
					Glow.corner(buffer, centre.add(to.scale(RADIUS)), bright);
					Glow.corner(buffer, centre.add(to.scale(edge)), 0xFFC62E);
					Glow.corner(buffer, centre.add(from.scale(edge)), 0xFFC62E);
				}
			}
		}
	}

	private static Vec3 direction(Vec3 across, Vec3 along, int segment) {
		double angle = segment * Mth.TWO_PI / SEGMENTS;
		return across.scale(Math.cos(angle)).add(along.scale(Math.sin(angle)));
	}
}
