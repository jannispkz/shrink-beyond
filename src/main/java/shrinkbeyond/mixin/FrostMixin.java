package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.giant.Frost;

/** Without the sun, snow and ice also come to places that are normally too warm for them. */
@Mixin(ServerLevel.class)
abstract class FrostMixin {
	@Inject(method = "tickPrecipitation", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$freeze(BlockPos column, CallbackInfo info) {
		if (Frost.precipitate((ServerLevel) (Object) this, column)) {
			info.cancel();
		}
	}
}
