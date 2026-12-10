package shrinkbeyond.mixin.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.giant.SkyBodies;

/** While everything is frozen, whatever falls from the sky is snow, everywhere in the overworld. */
@Mixin(LevelRenderer.class)
abstract class FrostWeatherMixin {
	@Shadow
	@Nullable
	private ClientLevel level;

	@Redirect(method = "renderSnowAndRain", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/biome/Biome;hasPrecipitation()Z"))
	private boolean shrinkbeyond$everywhere(Biome biome) {
		return this.level != null && SkyBodies.isSnowing(this.level) || biome.hasPrecipitation();
	}

	@Redirect(
		method = {"renderSnowAndRain", "tickRain"},
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/biome/Biome;getPrecipitationAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;")
	)
	private Biome.Precipitation shrinkbeyond$snow(Biome biome, BlockPos pos) {
		return this.level != null && SkyBodies.isSnowing(this.level) ? Biome.Precipitation.SNOW : biome.getPrecipitationAt(pos);
	}
}
