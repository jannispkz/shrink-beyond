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
 * The sun going home after someone let go of it: a glaring white ball that swells, lights up everything around, and then
 * shoots off to where it belongs in the sky at that time of day.
 */
public final class RisingSun {
	/** The part of the way it spends climbing and getting brighter, before it takes off. */
	private static final double SWELLING = 0.4;
	/** It is never drawn further out than this, only smaller, which looks the same. */
	private static final double DRAWN_AT = 90.0;

	@Nullable
	private static ClientLevel level;
	private static Vec3 from = Vec3.ZERO;
	private static int age;

	private RisingSun() {
	}

	static void register() {
		MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent.Post event) -> {
			Minecraft client = Minecraft.getInstance();
			if (level != null && !client.isPaused() && (client.level != level || ++age > SkyBodies.RISE_TICKS + 4)) {
				level = null;
			}
		});
		MinecraftForge.EVENT_BUS.addListener((RenderLevelStageEvent event) -> {
			if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES && level != null) {
				draw(event.getCamera(), event.getPartialTick());
			}
		});
		MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> level = null);
	}

	static void start(Vec3 spot) {
		level = Minecraft.getInstance().level;
		from = spot;
		age = 0;
	}

	/** How much it lights up everything right now, from 0 to 1. */
	public static float glare(float partialTick) {
		if (level == null) {
			return 0.0F;
		}
		double done = done(partialTick);
		// Brightest as it takes off, and gone once the real sun is back.
		return (float) (Mth.smoothstep(Math.min(1.0, done / 0.15)) * (1.0 - Mth.smoothstep(Mth.clamp((done - SWELLING) / 0.5, 0.0, 1.0))));
	}

	private static double done(float partialTick) {
		return Math.min(1.0, (age + partialTick) / SkyBodies.RISE_TICKS);
	}

	/** Where the sun belongs right now, as the game itself works it out while nobody has it. */
	private static Vec3 home(ClientLevel world) {
		double day = Mth.frac(world.getDayTime() / 24000.0 - 0.25);
		double angle = (day * 2.0 + 0.5 - Math.cos(day * Math.PI) / 2.0) / 3.0 * Math.PI * 2.0;
		Vec3 spot = new Vec3(-Math.sin(angle), Math.cos(angle), 0.0);
		// At night it is on the other side of the world. It still leaves upwards.
		return spot.y > 0.1 ? spot : new Vec3(0.0, 1.0, 0.0);
	}

	private static void draw(Camera camera, float partialTick) {
		double done = done(partialTick);
		double climbed = Mth.smoothstep(Math.min(1.0, done / SWELLING));
		double gone = Math.max(0.0, (done - SWELLING) / (1.0 - SWELLING));
		Vec3 at = from.add(0.0, 2.0 + 22.0 * climbed, 0.0).add(home(level).scale(1500.0 * gone * gone * gone));
		Vec3 offset = at.subtract(camera.getPosition());
		double distance = Math.max(0.01, offset.length());
		double drawn = Math.min(distance, DRAWN_AT);
		Vec3 centre = offset.scale(drawn / distance);
		// Far away it ends up about as big as the sun in the sky.
		double radius = Math.max((0.6 + 8.0 * climbed) * drawn / distance, 0.07 * drawn * gone);
		Vec3 right = centre.cross(new Vec3(0.0, 1.0, 0.0));
		right = right.lengthSqr() < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : right.normalize();
		Vec3 up = right.cross(centre).normalize();
		float flicker = 1.0F + 0.04F * Mth.sin((age + partialTick) * 2.3F);

		disc(false, centre, right, up, 0.0, radius, 0xFFFFFF, 1.0, 1.0);
		disc(true, centre, right, up, radius, radius * 1.8 * flicker, 0xFFFFF0, 0.95, 0.35);
		disc(true, centre, right, up, radius * 1.8 * flicker, radius * 6.0 * flicker, 0xFFE9A8, 0.35, 0.0);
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
