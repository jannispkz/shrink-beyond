package shrinkbeyond.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import shrinkbeyond.giant.SkyBodies;
import shrinkbeyond.pixel.LittleRain;
import shrinkbeyond.pixel.PixelBlockEntity;

/**
 * The game draws one sheet of rain or snow for every column of blocks, down to the top of the highest one. Where that
 * is a block of pixels, the sheet goes on from there in strips a pixel wide, each down to what is under it. The numbers
 * are the game's own, so the strips carry on where its sheet ends.
 */
public final class LittleRainView {
	private static final ResourceLocation RAIN = ResourceLocation.withDefaultNamespace("textures/environment/rain.png");
	private static final ResourceLocation SNOW = ResourceLocation.withDefaultNamespace("textures/environment/snow.png");
	private static final int STRIPS = 16;

	private LittleRainView() {
	}

	public static void draw(
		LightTexture lights, int ticks, float partialTick, double cameraX, double cameraY, double cameraZ, float[] sizesX, float[] sizesZ
	) {
		ClientLevel level = Minecraft.getInstance().level;
		float strength = level == null ? 0.0F : level.getRainLevel(partialTick);
		if (strength <= 0.0F) {
			return;
		}
		lights.turnOnLightLayer();
		RenderSystem.disableCull();
		RenderSystem.enableBlend();
		RenderSystem.enableDepthTest();
		RenderSystem.depthMask(Minecraft.useShaderTransparency());
		RenderSystem.setShader(GameRenderer::getParticleShader);
		for (Biome.Precipitation kind : new Biome.Precipitation[] {Biome.Precipitation.RAIN, Biome.Precipitation.SNOW}) {
			BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
			sheets(level, buffer, kind, strength, ticks, partialTick, cameraX, cameraY, cameraZ, sizesX, sizesZ);
			// Nothing to draw where no block of pixels is out in the weather.
			MeshData mesh = buffer.build();
			if (mesh != null) {
				RenderSystem.setShaderTexture(0, kind == Biome.Precipitation.RAIN ? RAIN : SNOW);
				BufferUploader.drawWithShader(mesh);
			}
		}
		RenderSystem.depthMask(true);
		RenderSystem.enableCull();
		RenderSystem.disableBlend();
		lights.turnOffLightLayer();
	}

	private static void sheets(
		ClientLevel level, BufferBuilder buffer, Biome.Precipitation kind, float strength, int ticks, float partialTick,
		double cameraX, double cameraY, double cameraZ, float[] sizesX, float[] sizesZ
	) {
		int middleX = Mth.floor(cameraX);
		int middleY = Mth.floor(cameraY);
		int middleZ = Mth.floor(cameraZ);
		int reach = Minecraft.useFancyGraphics() ? 10 : 5;
		boolean frozen = SkyBodies.isSnowing(level);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int z = middleZ - reach; z <= middleZ + reach; z++) {
			for (int x = middleX - reach; x <= middleX + reach; x++) {
				int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
				// The game draws nothing in the camera's own column.
				if (x == middleX && z == middleZ || top <= middleY - reach
					|| !(level.getBlockEntity(pos.set(x, top - 1, z)) instanceof PixelBlockEntity)) {
					continue;
				}
				Biome biome = level.getBiome(pos.set(x, cameraY, z)).value();
				int low = Math.max(middleY - reach, top);
				int high = Math.max(middleY + reach, top);
				if (!frozen && !biome.hasPrecipitation()
					|| (frozen ? Biome.Precipitation.SNOW : biome.getPrecipitationAt(pos.set(x, low, z))) != kind) {
					continue;
				}
				int size = (z - middleZ + 16) * 32 + x - middleX + 16;
				float acrossX = sizesX[size] * 0.5F;
				float acrossZ = sizesZ[size] * 0.5F;
				RandomSource random = RandomSource.create(x * x * 3121 + x * 45238971 ^ z * z * 418711 + z * 13761);
				double awayX = x + 0.5 - cameraX;
				double awayZ = z + 0.5 - cameraZ;
				float away = (float) Math.sqrt(awayX * awayX + awayZ * awayZ) / reach;
				int light = LevelRenderer.getLightColor(level, pos.set(x, Math.max(top, middleY), z));

				float slideU = 0.0F;
				float slideV;
				float alpha;
				if (kind == Biome.Precipitation.RAIN) {
					int offset = x * x * 3121 + x * 45238971 + z * z * 418711 + z * 13761 & 0xFF;
					float speed = 3.0F + random.nextFloat();
					slideV = -((ticks & 131071) + offset + partialTick) / 32.0F * speed % 32.0F;
					alpha = ((1.0F - away * away) * 0.5F + 0.5F) * strength;
				} else {
					float time = ticks + partialTick;
					float fall = -((ticks & 511) + partialTick) / 512.0F;
					slideU = (float) (random.nextDouble() + time * 0.01 * (float) random.nextGaussian());
					slideV = fall + (float) (random.nextDouble() + time * (float) random.nextGaussian() * 0.001);
					alpha = ((1.0F - away * away) * 0.3F + 0.5F) * strength;
					// Snow is drawn brighter than what is around it.
					light = (light >> 16 & 65535) * 3 + 240 >> 2 << 16 | (light & 65535) * 3 + 240 >> 2;
				}

				for (int strip = 0; strip < STRIPS; strip++) {
					float left = (float) strip / STRIPS;
					float right = (float) (strip + 1) / STRIPS;
					float leftX = x + 0.5F + acrossX * (2.0F * left - 1.0F);
					float leftZ = z + 0.5F + acrossZ * (2.0F * left - 1.0F);
					float rightX = x + 0.5F + acrossX * (2.0F * right - 1.0F);
					float rightZ = z + 0.5F + acrossZ * (2.0F * right - 1.0F);
					double floor = LittleRain.floor(level, (leftX + rightX) / 2.0, (leftZ + rightZ) / 2.0);
					double bottom = Math.max(floor, middleY - reach);
					double up = Math.min(top, middleY + reach);
					if (bottom >= up) {
						continue;
					}
					float upV = (float) (low + high - up) * 0.25F + slideV;
					float bottomV = (float) (low + high - bottom) * 0.25F + slideV;
					buffer.addVertex((float) (leftX - cameraX), (float) (up - cameraY), (float) (leftZ - cameraZ))
						.setUv(left + slideU, upV).setColor(1.0F, 1.0F, 1.0F, alpha).setLight(light);
					buffer.addVertex((float) (rightX - cameraX), (float) (up - cameraY), (float) (rightZ - cameraZ))
						.setUv(right + slideU, upV).setColor(1.0F, 1.0F, 1.0F, alpha).setLight(light);
					buffer.addVertex((float) (rightX - cameraX), (float) (bottom - cameraY), (float) (rightZ - cameraZ))
						.setUv(right + slideU, bottomV).setColor(1.0F, 1.0F, 1.0F, alpha).setLight(light);
					buffer.addVertex((float) (leftX - cameraX), (float) (bottom - cameraY), (float) (leftZ - cameraZ))
						.setUv(left + slideU, bottomV).setColor(1.0F, 1.0F, 1.0F, alpha).setLight(light);
				}
			}
		}
	}
}
