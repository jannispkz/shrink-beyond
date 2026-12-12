package shrinkbeyond.mixin.client;

import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.apache.commons.lang3.tuple.Pair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.pixel.LittleChoking;
import shrinkbeyond.size.TinySize;

/** A tiny head buried in little sand sees nothing but sand. Forge adds this method, so a mod with a class of its own may not have it. */
@Mixin(ScreenEffectRenderer.class)
abstract class ScreenEffectRendererMixin {
	@Inject(method = "getOverlayBlock", at = @At("RETURN"), cancellable = true, require = 0)
	private static void shrinkbeyond$buried(Player player, CallbackInfoReturnable<Pair<BlockState, BlockPos>> info) {
		if (info.getReturnValue() == null && TinySize.fitsInTinyPlaces(player)) {
			BlockState around = LittleChoking.blocksView(player.level(), player.getEyePosition());
			if (around != null) {
				info.setReturnValue(Pair.of(around, BlockPos.containing(player.getEyePosition())));
			}
		}
	}
}
