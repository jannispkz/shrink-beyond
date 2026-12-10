package shrinkbeyond.giant;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * What the planet looks like from space: a round map of the land around the spot a giant jumped from, wrapped around a
 * ball. Land that is loaded is painted block by block, like on a map. Everything further away only by what kind of land
 * it is, which takes no generating.
 */
public final class GlobeMap {
	/** Pixels across and down. */
	public static final int SIZE = 1024;
	/** Far away land is looked up once for this many pixels each way, about as coarse as the game stores it. */
	private static final int COARSE = 4;

	/**
	 * How bright things look from far above, compared to the colour the game tints them with. Measured in the game, so
	 * that the picture of the planet has the colours of the land it shows.
	 */
	private static final double LEAVES = 0.42;
	private static final double GRASS = 0.57;
	private static final double DEEP_WATER = 0.47;
	private static final double SHALLOW_WATER = 0.72;
	/** Flat ground on a map is a little darker than a slope that faces north. */
	private static final double FLAT = 0.87;

	private static final int UNKNOWN = -1;
	private static final int SAND = 0xDBD3A0;
	private static final int SNOW = 0xEEF3F6;
	private static final int ICE = 0x9CC3F0;
	private static final int STONE = 0x8C8C8C;
	private static final int TERRACOTTA = 0xBD6B3F;

	private GlobeMap() {
	}

	/**
	 * Where on the picture, from 0 to 1, the surface lies in this direction from the middle of the planet. Straight up is
	 * where the giant jumped. The direction has to be one block long.
	 */
	public static void project(double x, double y, double z, float[] spot) {
		double out = 0.5 * Math.acos(Mth.clamp(y, -1.0, 1.0)) / Math.PI;
		double side = Math.sqrt(x * x + z * z);
		spot[0] = (float) (0.5 + (side < 1.0E-9 ? 0.0 : out * x / side));
		spot[1] = (float) (0.5 + (side < 1.0E-9 ? out : out * z / side));
	}

	/** The other way around: how many blocks of the real world away from the middle a pixel is, or null outside the round map. */
	@Nullable
	public static Vec3 offset(int column, int row, double radius) {
		double x = (column + 0.5) / SIZE * 2.0 - 1.0;
		double z = (row + 0.5) / SIZE * 2.0 - 1.0;
		double out = Math.sqrt(x * x + z * z);
		if (out > 1.0) {
			return null;
		}
		double blocks = Math.PI * radius;
		return new Vec3(blocks * x, 0.0, blocks * z);
	}

	/** Red, green and blue for every pixel of a planet with this radius in blocks, row by row and packed. */
	public static CompletableFuture<byte[]> paint(ServerLevel level, Vec3 middle, double radius) {
		int[] colours = new int[SIZE * SIZE];
		Arrays.fill(colours, UNKNOWN);
		// Only the game's own thread may look at loaded chunks. They are all in the middle of the picture.
		int loaded = (level.getServer().getPlayerList().getViewDistance() + 2) * 16;
		int reach = Math.min(SIZE / 2, Mth.ceil(loaded / (Math.PI * radius) * SIZE / 2.0));
		for (int row = SIZE / 2 - reach; row < SIZE / 2 + reach; row++) {
			for (int column = SIZE / 2 - reach; column < SIZE / 2 + reach; column++) {
				Vec3 offset = offset(column, row, radius);
				if (offset == null) {
					continue;
				}
				int x = Mth.floor(middle.x + offset.x);
				int z = Mth.floor(middle.z + offset.z);
				LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
				if (chunk != null) {
					colours[row * SIZE + column] = block(level, chunk, x, z);
				}
			}
		}
		// The rest takes a moment, and nobody has to stand still for it.
		return CompletableFuture.supplyAsync(() -> finish(level, middle, radius, colours), Util.backgroundExecutor());
	}

	private static byte[] finish(ServerLevel level, Vec3 middle, double radius, int[] colours) {
		byte[] picture = new byte[SIZE * SIZE * 3];
		int cells = SIZE / COARSE;
		int[] lands = new int[cells * cells];
		Arrays.fill(lands, UNKNOWN);
		for (int row = 0; row < SIZE; row++) {
			for (int column = 0; column < SIZE; column++) {
				int index = row * SIZE + column;
				int colour = colours[index];
				if (colour == UNKNOWN) {
					int cell = row / COARSE * cells + column / COARSE;
					if (lands[cell] == UNKNOWN) {
						Vec3 offset = offset(column / COARSE * COARSE + COARSE / 2, row / COARSE * COARSE + COARSE / 2, radius);
						lands[cell] = offset == null ? 0 : land(level, Mth.floor(middle.x + offset.x), Mth.floor(middle.z + offset.z));
					}
					colour = lands[cell];
				}
				picture[index * 3] = (byte) (colour >> 16);
				picture[index * 3 + 1] = (byte) (colour >> 8);
				picture[index * 3 + 2] = (byte) colour;
			}
		}
		return pack(picture);
	}

	/** Wide areas of the same colour take next to no room this way. */
	private static byte[] pack(byte[] picture) {
		Deflater deflater = new Deflater(Deflater.BEST_SPEED);
		deflater.setInput(picture);
		deflater.finish();
		ByteArrayOutputStream packed = new ByteArrayOutputStream(picture.length / 8);
		byte[] buffer = new byte[65536];
		while (!deflater.finished()) {
			packed.write(buffer, 0, deflater.deflate(buffer));
		}
		deflater.end();
		return packed.toByteArray();
	}

	/** The picture as it was before packing. */
	public static byte[] unpack(byte[] packed) {
		byte[] picture = new byte[SIZE * SIZE * 3];
		Inflater inflater = new Inflater();
		inflater.setInput(packed);
		try {
			int done = 0;
			while (done < picture.length && !inflater.finished()) {
				done += inflater.inflate(picture, done, picture.length - done);
			}
		} catch (DataFormatException error) {
			throw new IllegalArgumentException(error);
		} finally {
			inflater.end();
		}
		return picture;
	}

	/** A little grain, so that wide areas of the same land do not look flat. The same for a pixel every time. */
	public static int grain(int colour, int column, int row) {
		return brighten(colour, 0.94 + 0.12 * (Math.floorMod(Mth.getSeed(column, 0, row), 1000L) / 1000.0));
	}

	/** The colour of the highest block, seen from above. */
	private static int block(ServerLevel level, LevelChunk chunk, int x, int z) {
		int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);
		BlockState state = chunk.getBlockState(pos);
		MapColor map = state.getMapColor(level, pos);
		while (map == MapColor.NONE && pos.getY() > level.getMinBuildHeight()) {
			state = chunk.getBlockState(pos.move(0, -1, 0));
			map = state.getMapColor(level, pos);
		}
		Holder<Biome> biome = level.getBiome(pos);
		if (state.getFluidState().is(FluidTags.WATER)) {
			int depth = pos.getY() - chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, x & 15, z & 15);
			return brighten(biome.value().getWaterColor(), SHALLOW_WATER - (SHALLOW_WATER - DEEP_WATER) * Math.min(1.0, depth / 14.0));
		}
		// Like on a map, slopes facing north are bright and those facing south are dark, so hills and roofs stand out.
		LevelChunk north = (z & 15) > 0 ? chunk : level.getChunkSource().getChunkNow(x >> 4, z - 1 >> 4);
		int step = north == null ? 0 : pos.getY() - north.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z - 1 & 15) + 1;
		double relief = step > 0 ? 1.0 : step < 0 ? 0.74 : FLAT;
		// Higher spots are a bit brighter as well.
		relief *= 1.0 + 0.12 * Mth.clamp((pos.getY() - level.getSeaLevel()) / 40.0, -1.0, 1.0);
		if (state.is(BlockTags.LEAVES)) {
			return brighten(foliage(biome.value()), LEAVES / FLAT * relief);
		}
		return map == MapColor.GRASS || map == MapColor.PLANT ? brighten(grass(biome.value()), GRASS / FLAT * relief) : brighten(map.col, relief);
	}

	/** What the kind of land at this spot looks like from far up. */
	private static int land(ServerLevel level, int x, int z) {
		Holder<Biome> biome = level.getUncachedNoiseBiome(x >> 2, level.getSeaLevel() >> 2, z >> 2);
		boolean cold = biome.value().getBaseTemperature() < 0.15F;
		if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER)) {
			return cold ? ICE : brighten(biome.value().getWaterColor(), biome.is(BiomeTags.IS_DEEP_OCEAN) ? DEEP_WATER : biome.is(BiomeTags.IS_OCEAN) ? DEEP_WATER + 0.04 : SHALLOW_WATER - 0.07);
		}
		if (cold) {
			return SNOW;
		}
		if (biome.is(BiomeTags.IS_BEACH) || biome.is(Biomes.DESERT)) {
			return SAND;
		}
		if (biome.is(BiomeTags.IS_BADLANDS)) {
			return TERRACOTTA;
		}
		if (biome.is(BiomeTags.IS_MOUNTAIN)) {
			return STONE;
		}
		if (biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_JUNGLE) || biome.is(BiomeTags.IS_TAIGA)) {
			return brighten(foliage(biome.value()), LEAVES);
		}
		return brighten(grass(biome.value()), GRASS);
	}

	// The game reads these from a picture that a server does not have, so they are worked out here.
	private static int grass(Biome biome) {
		return biome.getModifiedSpecialEffects().getGrassColorOverride().orElseGet(() -> climate(biome, 0xBFB755, 0x47CD33, 0x80B497));
	}

	private static int foliage(Biome biome) {
		return biome.getModifiedSpecialEffects().getFoliageColorOverride().orElseGet(() -> climate(biome, 0xAEA42A, 0x1ABF00, 0x60A17B));
	}

	private static int climate(Biome biome, int hotAndDry, int hotAndWet, int cold) {
		float heat = Mth.clamp(biome.getBaseTemperature(), 0.0F, 1.0F);
		float wet = Mth.clamp(biome.getModifiedClimateSettings().downfall(), 0.0F, 1.0F) * heat;
		int colour = 0;
		for (int shift = 0; shift <= 16; shift += 8) {
			float channel = (heat - wet) * (hotAndDry >> shift & 255) + wet * (hotAndWet >> shift & 255) + (1.0F - heat) * (cold >> shift & 255);
			colour |= Mth.clamp((int) channel, 0, 255) << shift;
		}
		return colour;
	}

	private static int brighten(int colour, double times) {
		int result = 0;
		for (int shift = 0; shift <= 16; shift += 8) {
			result |= Mth.clamp((int) ((colour >> shift & 255) * times), 0, 255) << shift;
		}
		return result;
	}
}
