package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.saveddata.maps.MapBanner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.play.LittleKeepsakes;

/** Maps also see a banner that is only one pixel, and keep its mark for as long as it is there. */
@Mixin(MapBanner.class)
abstract class MapBannerMixin {
	@Inject(method = "fromWorld", at = @At("HEAD"), cancellable = true)
	private static void shrinkbeyond$seeLittleBanners(BlockGetter level, BlockPos pos, CallbackInfoReturnable<MapBanner> info) {
		MapBanner little = LittleKeepsakes.onMaps(level, pos);
		if (little != null) {
			info.setReturnValue(little);
		}
	}
}
