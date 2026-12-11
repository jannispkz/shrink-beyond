package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.play.LittleWeather;

/** The weather reaches little things too. */
@Mixin(ServerLevel.class)
abstract class LittleWeatherMixin {
	@Inject(method = "tickPrecipitation", at = @At("TAIL"))
	private void shrinkbeyond$littleWeather(BlockPos column, CallbackInfo info) {
		LittleWeather.precipitate((ServerLevel) (Object) this, column);
	}
}
