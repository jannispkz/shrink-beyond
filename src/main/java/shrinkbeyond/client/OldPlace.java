package shrinkbeyond.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * What the real world looked like right before the player got too small for it. Someone that small would still see the
 * same trees and hills around them, so they are the sky of the gap between two pixels.
 */
public final class OldPlace {
	private static final double DARKEST = 0.04;

	@Nullable
	private static Panorama pictures;
	/** Keeps what lives there moving in those pictures. */
	@Nullable
	private static LivingView living;
	private static Vec3 horizon = Vec3.ZERO;
	/** How bright the ground was, for red, green and blue. */
	private static Vec3 light = new Vec3(1.0, 1.0, 1.0);
	@Nullable
	private static Biome biome;

	private OldPlace() {
	}

	public static boolean isKnown() {
		return pictures != null;
	}

	@Nullable
	static Panorama pictures() {
		return pictures;
	}

	@Nullable
	static LivingView living() {
		return living;
	}

	/** What the land looks like where it meets the sky. */
	static Vec3 horizon() {
		return horizon;
	}

	static Vec3 light() {
		return light;
	}

	@Nullable
	public static Biome biome() {
		return biome;
	}

	/** What the server still knows about the place, for a game that was started or joined anew. */
	public static void recall(Identifier id, float brightness) {
		Minecraft client = Minecraft.getInstance();
		if (pictures != null || client.level == null) {
			return;
		}
		light = new Vec3(brightness, brightness, brightness);
		biome = client.level.registryAccess().lookupOrThrow(Registries.BIOME).getValue(id);
	}

	/** On leaving the world, whose places the next one knows nothing about. */
	static void forget() {
		if (pictures != null) {
			pictures.close();
		}
		if (living != null) {
			living.close();
		}
		pictures = null;
		living = null;
		horizon = Vec3.ZERO;
		light = new Vec3(1.0, 1.0, 1.0);
		biome = null;
	}

	static void remember(Minecraft client) {
		forget();
		pictures = Panorama.take(client);
		horizon = pictures.horizon();
		PixelShades.remember(client);

		ClientLevel level = client.level;
		BlockPos eyes = BlockPos.containing(client.player.getEyePosition());
		biome = level.getBiome(eyes).value();
		Vec3 daylight = PixelShades.colourBelow(client);
		if (daylight == null) {
			double sky = level.getBrightness(LightLayer.SKY, eyes) * level.environmentAttributes().getValue(EnvironmentAttributes.SKY_LIGHT_FACTOR, eyes);
			double brightness = Math.max(DARKEST, Math.max(sky, level.getBrightness(LightLayer.BLOCK, eyes)) / 15.0);
			light = new Vec3(brightness, brightness, brightness);
		} else {
			Vec3 colour = Panorama.ground(client);
			double gamma = client.options.gamma().get();
			light = new Vec3(light(colour.x / daylight.x, gamma), light(colour.y / daylight.y, gamma), light(colour.z / daylight.z, gamma));
		}
		living = LivingView.of(client, pictures);
	}

	/** The game makes all light a bit brighter before it uses it. This finds out what it was before that. */
	private static double light(double brightness, double gamma) {
		double low = DARKEST;
		double high = 1.0;
		for (int i = 0; i < 12; i++) {
			double middle = (low + high) / 2.0;
			if (Mth.lerp(gamma, middle, 1.0 - Math.pow(1.0 - middle, 4.0)) < brightness) {
				low = middle;
			} else {
				high = middle;
			}
		}
		return low;
	}
}
