package shrinkbeyond.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.depth.GapGenerator;
import shrinkbeyond.pixel.PixelGrid;

/** Every pixel of a block has its own shade. It keeps that shade for players who are so small that it is a whole land. */
final class PixelShades {
	/** In pixels. It starts over after this many, which is further than anyone can see. */
	private static final int WIDTH = 32;
	private static final int SAME = 0xFF7F7F7F;

	@Nullable
	private static TextureResources picture;
	private static double shiftX;
	private static double shiftZ;

	private PixelShades() {
	}

	/** The shade of each pixel around the player, compared to the block it belongs to. */
	static void remember(Minecraft client) {
		Vec3 feet = client.player.position();
		int middleX = Mth.floor(feet.x * PixelGrid.SIZE);
		int middleZ = Mth.floor(feet.z * PixelGrid.SIZE);
		int y = Mth.floor(feet.y - 0.001);
		NativeImage shades = new NativeImage(WIDTH, WIDTH, false);
		for (int x = middleX - WIDTH / 2; x < middleX + WIDTH / 2; x++) {
			for (int z = middleZ - WIDTH / 2; z < middleZ + WIDTH / 2; z++) {
				shades.setPixel(Math.floorMod(x, WIDTH), Math.floorMod(z, WIDTH), shade(client, (x + 0.5) / PixelGrid.SIZE, y, (z + 0.5) / PixelGrid.SIZE));
			}
		}
		if (picture != null) {
			picture.close();
		}
		picture = TextureResources.from2dImage(() -> "Shrink Beyond shades", shades);
		shades.close();
		shiftX = middleX;
		shiftZ = middleZ;
	}

	/** The colour of the pixel below the player in broad daylight, or null when there is none. */
	@Nullable
	static Vec3 colourBelow(Minecraft client) {
		Vec3 feet = client.player.position();
		Top top = top(client, feet.x, Mth.floor(feet.y - 0.001), feet.z);
		if (top == null) {
			return null;
		}
		return new Vec3(
			ARGB.red(top.pixel) * ARGB.red(top.tint),
			ARGB.green(top.pixel) * ARGB.green(top.tint),
			ARGB.blue(top.pixel) * ARGB.blue(top.tint)
		).scale(1.0 / (255.0 * 255.0));
	}

	/** The pixel the player is on now is the one they were on when they got smaller. */
	static void arrive(Vec3 position) {
		shiftX -= Math.floor(position.x / GapGenerator.PIXEL);
		shiftZ -= Math.floor(position.z / GapGenerator.PIXEL);
	}

	@Nullable
	static TextureHandle picture() {
		return picture;
	}

	/** Which shade is right below the camera. */
	static float x(Vec3 camera) {
		return (float) Mth.positiveModulo(camera.x / GapGenerator.PIXEL + shiftX, WIDTH);
	}

	static float z(Vec3 camera) {
		return (float) Mth.positiveModulo(camera.z / GapGenerator.PIXEL + shiftZ, WIDTH);
	}

	private static int shade(Minecraft client, double x, int y, double z) {
		Top top = top(client, x, y, z);
		return top == null ? SAME : compare(top.sprite, top.pixel);
	}

	/** @param tint the colour of the grass or the leaves in this biome */
	private record Top(TextureAtlasSprite sprite, int pixel, int tint) {
	}

	/** What a block looks like from above at one spot. */
	@Nullable
	private static Top top(Minecraft client, double x, int y, double z) {
		ClientLevel level = client.level;
		BlockPos pos = BlockPos.containing(x, y, z);
		BlockState state = level.getBlockState(pos);
		RandomSource random = RandomSource.create(state.getSeed(pos));
		for (BakedQuad quad : Models.quads(Models.parts(Models.of(state), level, pos, state, random), Direction.UP)) {
			float[] spot = spot(quad, (float) (x - pos.getX()), (float) (z - pos.getZ()));
			if (spot != null) {
				TextureAtlasSprite sprite = Quads.sprite(quad);
				int width = sprite.contents().width();
				int height = sprite.contents().height();
				double across = (spot[0] - sprite.getU0()) / (sprite.getU1() - sprite.getU0());
				double down = (spot[1] - sprite.getV0()) / (sprite.getV1() - sprite.getV0());
				int pixel = sprite.getPixelRGBA(0, Math.clamp((int) (across * width), 0, width - 1), Math.clamp((int) (down * height), 0, height - 1));
				// Leaves have holes.
				return isHole(pixel) ? null : new Top(sprite, pixel, tint(client, level, pos, state, quad.materialInfo().tintIndex()));
			}
		}
		return null;
	}

	private static int tint(Minecraft client, ClientLevel level, BlockPos pos, BlockState state, int index) {
		BlockTintSource source = index < 0 ? null : client.getBlockColors().getTintSource(state, index);
		return source == null ? -1 : source.colorInWorld(state, level, pos);
	}

	/** Where on the texture a point on top of a block is, or null when this part of the block is somewhere else. */
	@Nullable
	private static float[] spot(BakedQuad quad, float x, float z) {
		float[] u = new float[4];
		float[] v = new float[4];
		float[] cornerX = new float[4];
		float[] cornerZ = new float[4];
		for (int i = 0; i < 4; i++) {
			cornerX[i] = quad.position(i).x();
			cornerZ[i] = quad.position(i).z();
			u[i] = UVPair.unpackU(quad.packedUV(i));
			v[i] = UVPair.unpackV(quad.packedUV(i));
		}
		float along = part(cornerX, cornerZ, 1, x, z);
		float across = part(cornerX, cornerZ, 3, x, z);
		if (!(along >= 0.0F && along <= 1.0F && across >= 0.0F && across <= 1.0F)) {
			return null;
		}
		return new float[] {
			u[0] + (u[1] - u[0]) * along + (u[3] - u[0]) * across,
			v[0] + (v[1] - v[0]) * along + (v[3] - v[0]) * across
		};
	}

	/** How far a point is on the way from the first corner to another one. */
	private static float part(float[] cornerX, float[] cornerZ, int corner, float x, float z) {
		float wayX = cornerX[corner] - cornerX[0];
		float wayZ = cornerZ[corner] - cornerZ[0];
		return ((x - cornerX[0]) * wayX + (z - cornerZ[0]) * wayZ) / (wayX * wayX + wayZ * wayZ);
	}

	private static boolean isHole(int pixel) {
		return ARGB.alpha(pixel) < 128;
	}

	private static int compare(TextureAtlasSprite sprite, int pixel) {
		int width = sprite.contents().width();
		int height = sprite.contents().height();
		double red = 0.0;
		double green = 0.0;
		double blue = 0.0;
		double count = 0.0;
		for (int i = 0; i < width * height; i++) {
			int other = sprite.getPixelRGBA(0, i % width, i / width);
			if (!isHole(other)) {
				red += ARGB.red(other);
				green += ARGB.green(other);
				blue += ARGB.blue(other);
				count++;
			}
		}
		return ARGB.color(255, half(ARGB.red(pixel), red / count), half(ARGB.green(pixel), green / count), half(ARGB.blue(pixel), blue / count));
	}

	private static int half(int part, double average) {
		return (int) Math.clamp(127.0 * part / Math.max(average, 1.0), 0.0, 255.0);
	}
}
