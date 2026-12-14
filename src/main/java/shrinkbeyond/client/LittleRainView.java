package shrinkbeyond.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.ParticleRenderPipelineVariant;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.pixel.LittleRain;
import shrinkbeyond.pixel.PixelBlockEntity;

/**
 * The game draws one sheet of rain or snow for every column of blocks, down to the top of the highest one. Where that
 * is a block of pixels, the sheet goes on from there in strips a pixel wide, each down to what is under it. The numbers
 * are the game's own, so the strips carry on where its sheet ends.
 */
public final class LittleRainView {
	private static final Identifier RAIN = Identifier.withDefaultNamespace("textures/environment/rain.png");
	private static final Identifier SNOW = Identifier.withDefaultNamespace("textures/environment/snow.png");
	private static final int STRIPS = 16;
	private static final int MEMORY = 1 << 16;

	/** How the game makes one of its sheets. */
	public interface Sheets {
		WeatherEffectRenderer.ColumnInstance make(
			Biome.Precipitation kind, RandomSource random, long ticks, int x, int bottom, int top, int z, int light, float partialTick
		);
	}

	/** The part of a sheet that hangs into a block of pixels. Counts from the camera. */
	private record Strip(
		float leftX, float leftZ, float rightX, float rightZ, float top, float bottom, float leftU, float rightU, float topV, float bottomV, int color, int light
	) {
	}

	private static final List<Strip> RAIN_STRIPS = new ArrayList<>();
	private static final List<Strip> SNOW_STRIPS = new ArrayList<>();
	@Nullable
	private static ByteBufferBuilder memory;

	private LittleRainView() {
	}

	/** Finds out where there is something to draw. Called after the game did the same. */
	public static void look(ClientLevel level, float partialTick, Vec3 camera, WeatherRenderState weather, Sheets sheets) {
		RAIN_STRIPS.clear();
		SNOW_STRIPS.clear();
		if (weather.intensity <= 0.0F) {
			return;
		}
		int reach = weather.radius;
		int middleX = Mth.floor(camera.x);
		int middleY = Mth.floor(camera.y);
		int middleZ = Mth.floor(camera.z);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		RandomSource random = RandomSource.create();
		for (int z = middleZ - reach; z <= middleZ + reach; z++) {
			for (int x = middleX - reach; x <= middleX + reach; x++) {
				int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
				// The game draws nothing in the camera's own column.
				if (x == middleX && z == middleZ || top <= middleY - reach
					|| !(level.getBlockEntity(pos.set(x, top - 1, z)) instanceof PixelBlockEntity)) {
					continue;
				}
				Biome.Precipitation kind = level.getPrecipitationAt(pos.set(x, middleY, z));
				if (kind == Biome.Precipitation.NONE) {
					continue;
				}
				int light = LightCoordsUtil.getLightCoords(level, pos.set(x, Math.max(top, middleY), z));
				random.setSeed(x * x * 3121 + x * 45238971 ^ z * z * 418711 + z * 13761);
				cut(
					level, camera, weather, kind,
					sheets.make(
						kind, random, level.getGameTime(), x, Math.max(middleY - reach, top), Math.max(middleY + reach, top), z, light, partialTick
					),
					top
				);
			}
		}
	}

	private static void cut(
		ClientLevel level, Vec3 camera, WeatherRenderState weather, Biome.Precipitation kind, WeatherEffectRenderer.ColumnInstance sheet, int top
	) {
		int awayX = sheet.x() - Mth.floor(camera.x);
		int awayZ = sheet.z() - Mth.floor(camera.z);
		float acrossX = -awayZ / Mth.length(awayX, awayZ);
		float acrossZ = awayX / Mth.length(awayX, awayZ);
		float far = (float) Mth.lengthSquared(sheet.x() + 0.5 - camera.x, sheet.z() + 0.5 - camera.z) / (weather.radius * weather.radius);
		float solid = Mth.lerp(Math.min(far, 1.0F), kind == Biome.Precipitation.RAIN ? 1.0F : 0.8F, 0.5F) * weather.intensity;
		int middleY = Mth.floor(camera.y);
		for (int strip = 0; strip < STRIPS; strip++) {
			float left = (float) strip / STRIPS;
			float right = (float) (strip + 1) / STRIPS;
			double leftX = sheet.x() + 0.5 + acrossX * (left - 0.5);
			double leftZ = sheet.z() + 0.5 + acrossZ * (left - 0.5);
			double rightX = sheet.x() + 0.5 + acrossX * (right - 0.5);
			double rightZ = sheet.z() + 0.5 + acrossZ * (right - 0.5);
			double bottom = Math.max(LittleRain.floor(level, (leftX + rightX) / 2.0, (leftZ + rightZ) / 2.0), middleY - weather.radius);
			double up = Math.min(top, middleY + weather.radius);
			if (bottom >= up) {
				continue;
			}
			(kind == Biome.Precipitation.RAIN ? RAIN_STRIPS : SNOW_STRIPS).add(new Strip(
				(float) (leftX - camera.x), (float) (leftZ - camera.z), (float) (rightX - camera.x), (float) (rightZ - camera.z),
				(float) (up - camera.y), (float) (bottom - camera.y), sheet.uOffset() + left, sheet.uOffset() + right,
				(float) (sheet.bottomY() + sheet.topY() - up) * 0.25F + sheet.vOffset(),
				(float) (sheet.bottomY() + sheet.topY() - bottom) * 0.25F + sheet.vOffset(), ARGB.white(solid), sheet.lightCoords()
			));
		}
	}

	/** Called before anything is drawn. */
	static void load() {
		Brush.load(RAIN, SNOW);
	}

	/** Called after the game drew its sheets, with the picture they went into. */
	public static void draw(RenderPass pass, @Nullable OitStage stage) {
		draw(pass, stage, RAIN, RAIN_STRIPS);
		draw(pass, stage, SNOW, SNOW_STRIPS);
	}

	private static void draw(RenderPass pass, @Nullable OitStage stage, Identifier looks, List<Strip> strips) {
		// Nothing to draw where no block of pixels is out in the weather.
		if (strips.isEmpty()) {
			return;
		}
		if (memory == null) {
			memory = new ByteBufferBuilder(MEMORY);
		}
		BufferBuilder builder = new BufferBuilder(memory, PrimitiveTopology.QUADS, DefaultVertexFormat.PARTICLE);
		for (Strip strip : strips) {
			builder.addVertex(strip.leftX, strip.top, strip.leftZ).setUv(strip.leftU, strip.topV).setColor(strip.color).setLight(strip.light);
			builder.addVertex(strip.rightX, strip.top, strip.rightZ).setUv(strip.rightU, strip.topV).setColor(strip.color).setLight(strip.light);
			builder.addVertex(strip.rightX, strip.bottom, strip.rightZ).setUv(strip.rightU, strip.bottomV).setColor(strip.color).setLight(strip.light);
			builder.addVertex(strip.leftX, strip.bottom, strip.leftZ).setUv(strip.leftU, strip.bottomV).setColor(strip.color).setLight(strip.light);
		}
		Minecraft client = Minecraft.getInstance();
		TextureHandle texture = client.getTextureManager().getTexture(looks);
		try (MeshData mesh = builder.buildOrThrow()) {
			pass.setPipeline(RenderSystem.getCompiledPipeline(
				RenderPipelines.particle(new RenderPipelines.ParticleParameters(ParticleRenderPipelineVariant.WEATHER, stage)), pass.activeSubpass()
			));
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("DynamicTransforms", RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrixCopy()));
			pass.setUniform("Sampler0", texture.textureView(), texture.sampler());
			pass.setUniform("Sampler2", client.gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			Brush.put(pass, mesh);
		}
	}
}
