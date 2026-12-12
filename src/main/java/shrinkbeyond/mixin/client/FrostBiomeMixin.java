package shrinkbeyond.mixin.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.client.FrostWeather;

/** See {@link FrostWeatherMixin}. */
@Mixin(Biome.class)
abstract class FrostBiomeMixin {
	@Inject(method = "hasPrecipitation", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$everywhere(CallbackInfoReturnable<Boolean> result) {
		if (FrostWeather.isHere()) {
			result.setReturnValue(true);
		}
	}

	@Inject(method = "getPrecipitationAt", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$snow(BlockPos pos, CallbackInfoReturnable<Biome.Precipitation> result) {
		if (FrostWeather.isHere()) {
			result.setReturnValue(Biome.Precipitation.SNOW);
		}
	}
}
