package shrinkbeyond.mixin.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ColorResolver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.client.OldPlace;
import shrinkbeyond.depth.Depth;

@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
	/** The grass between the pixels is as green as the grass the player came from. */
	@Inject(method = "getBlockTint", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$sameGrass(BlockPos pos, ColorResolver resolver, CallbackInfoReturnable<Integer> result) {
		if (OldPlace.isKnown() && Depth.of((ClientLevel) (Object) this) == Depth.GAP) {
			result.setReturnValue(resolver.getColor(OldPlace.biome(), pos.getX(), pos.getZ()));
		}
	}
}
