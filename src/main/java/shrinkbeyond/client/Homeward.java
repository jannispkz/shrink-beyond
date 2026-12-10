package shrinkbeyond.client;

import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import shrinkbeyond.giant.SkyBodies;

/**
 * The sun or the moon going home after someone let go of it. A ball that swells and then shoots off to where it belongs
 * in the sky at that time of day: the sun glaring white and lighting up everything around, the moon pale and quiet.
 */
public final class Homeward {
	/** The part of the way it spends climbing and getting bigger, before it takes off. */
	private static final double SWELLING = 0.4;
	/** It is never drawn further out than this, only smaller, which looks the same. */
	private static final double DRAWN_AT = 90.0;
	/** Where the darker patches of the moon are: right, up and size, in parts of its radius. */
	private static final double[][] SEAS = {{-0.35, 0.3, 0.3}, {0.2, 0.42, 0.18}, {0.3, -0.15, 0.26}, {-0.12, -0.45, 0.15}};

	private static final Flight SUN = new Flight(true);
	private static final Flight MOON = new Flight(false);

	private static final class Flight {
		private final boolean sun;
		/** Null while it is not flying. */
		@Nullable
		private ClientLevel level;
		private Vec3 from = Vec3.ZERO;
		private int age;

		private Flight(boolean sun) {
			this.sun = sun;
		}

		private double done(float partialTick) {
			return Math.min(1.0, (this.age + partialTick) / SkyBodies.RISE_TICKS);
		}

		private void tick(Minecraft client) {
			if (this.level != null && !client.isPaused() && (client.level != this.level || ++this.age > SkyBodies.RISE_TICKS + 4)) {
				this.level = null;
			}
		}
	}

	private Homeward() {
	}

	static void register() {
		MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent.Post event) -> {
			SUN.tick(Minecraft.getInstance());
			MOON.tick(Minecraft.getInstance());
		});
		MinecraftForge.EVENT_BUS.addListener((RenderLevelStageEvent event) -> {
			if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
				draw(SUN, event.getCamera(), event.getPartialTick());
				draw(MOON, event.getCamera(), event.getPartialTick());
			}
		});
		MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
			SUN.level = null;
			MOON.level = null;
		});
	}

	static void start(Vec3 spot, boolean sun) {
		Flight flight = sun ? SUN : MOON;
		flight.level = Minecraft.getInstance().level;
		flight.from = spot;
		flight.age = 0;
	}

	/** How much the sun lights up everything on its way, from 0 to 1. */
	public static float glare(float partialTick) {
		if (SUN.level == null) {
			return 0.0F;
		}
		double done = SUN.done(partialTick);
		// Brightest as it takes off, and gone once the real sun is back.
		return (float) (Mth.smoothstep(Math.min(1.0, done / 0.15)) * (1.0 - Mth.smoothstep(Mth.clamp((done - SWELLING) / 0.5, 0.0, 1.0))));
	}

	/** Where it belongs right now. The moon is always across from the sun. */
	private static Vec3 home(ClientLevel world, boolean sun) {
		double day = Mth.frac(world.getDayTime() / 24000.0 - 0.25);
		double angle = (day * 2.0 + 0.5 - Math.cos(day * Math.PI) / 2.0) / 3.0 * Math.PI * 2.0;
		Vec3 spot = new Vec3(-Math.sin(angle), Math.cos(angle), 0.0).scale(sun ? 1.0 : -1.0);
		// Below the horizon it is on the other side of the world. It still leaves upwards.
		return spot.y > 0.1 ? spot : new Vec3(0.0, 1.0, 0.0);
	}

	private static void draw(Flight flight, Camera camera, float partialTick) {
		if (flight.level == null) {
			return;
		}
		double done = flight.done(partialTick);
		double climbed = Mth.smoothstep(Math.min(1.0, done / SWELLING));
		double gone = Math.max(0.0, (done - SWELLING) / (1.0 - SWELLING));
		Vec3 at = flight.from.add(0.0, 2.0 + 22.0 * climbed, 0.0).add(home(flight.level, flight.sun).scale(1500.0 * gone * gone * gone));
		Vec3 offset = at.subtract(camera.getPosition());
		double distance = Math.max(0.01, offset.length());
		double drawn = Math.min(distance, DRAWN_AT);
		Vec3 centre = offset.scale(drawn / distance);
		// Far away it ends up about as big as it is in the sky.
		double radius = Math.max((0.6 + (flight.sun ? 8.0 : 5.0) * climbed) * drawn / distance, (flight.sun ? 0.07 : 0.045) * drawn * gone);
		Vec3 right = centre.cross(new Vec3(0.0, 1.0, 0.0));
		right = right.lengthSqr() < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : right.normalize();
		Vec3 up = right.cross(centre).normalize();

		if (flight.sun) {
			float flicker = 1.0F + 0.04F * Mth.sin((flight.age + partialTick) * 2.3F);
			disc(false, centre, right, up, 0.0, radius, 0xFFFFFF, 1.0, 1.0);
			disc(true, centre, right, up, radius, radius * 1.8 * flicker, 0xFFFFF0, 0.95, 0.35);
			disc(true, centre, right, up, radius * 1.8 * flicker, radius * 6.0 * flicker, 0xFFE9A8, 0.35, 0.0);
			return;
		}
		disc(false, centre, right, up, 0.0, radius, 0xDDE1EA, 1.0, 1.0);
		for (double[] sea : SEAS) {
			Vec3 middle = centre.add(right.scale(sea[0] * radius)).add(up.scale(sea[1] * radius));
			disc(false, middle, right, up, 0.0, sea[2] * radius, 0xAAB1C2, 0.9, 0.6);
		}
		disc(true, centre, right, up, radius, radius * 2.6, 0xA9BCE8, 0.3, 0.0);
	}

	/** A ring around the middle that fades from one edge to the other. */
	private static void disc(boolean light, Vec3 centre, Vec3 right, Vec3 up, double inner, double outer, int colour, double atInner, double atOuter) {
		Glow.draw(light, false, buffer -> {
			for (int i = 0; i < 48; i++) {
				double angle = i * Math.PI / 24.0;
				double next = (i + 1) * Math.PI / 24.0;
				Vec3 first = right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
				Vec3 second = right.scale(Math.cos(next)).add(up.scale(Math.sin(next)));
				Glow.corner(buffer, centre.add(first.scale(inner)), Glow.colour(colour, atInner));
				Glow.corner(buffer, centre.add(second.scale(inner)), Glow.colour(colour, atInner));
				Glow.corner(buffer, centre.add(second.scale(outer)), Glow.colour(colour, atOuter));
				Glow.corner(buffer, centre.add(first.scale(outer)), Glow.colour(colour, atOuter));
			}
		});
	}
}
