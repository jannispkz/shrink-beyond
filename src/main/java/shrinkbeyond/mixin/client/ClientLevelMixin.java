package shrinkbeyond.mixin.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shrinkbeyond.client.OldPlace;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.giant.SkyBodies;

@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
	/** The grass between the pixels is as green as the grass the player came from. */
	@Inject(method = "getBlockTint", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$sameGrass(BlockPos pos, ColorResolver resolver, CallbackInfoReturnable<Integer> result) {
		if (OldPlace.biome() != null && Depth.of((ClientLevel) (Object) this) == Depth.GAP) {
			result.setReturnValue(resolver.getColor(OldPlace.biome(), pos.getX(), pos.getZ()));
		}
	}

	/** While everything is frozen, whatever falls from the sky is snow, everywhere in the overworld. */
	@Inject(method = "getPrecipitationAt", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$onlySnow(BlockPos pos, CallbackInfoReturnable<Biome.Precipitation> result) {
		ClientLevel level = (ClientLevel) (Object) this;
		if (SkyBodies.isSnowing(level) && level.hasChunkAt(pos)) {
			result.setReturnValue(Biome.Precipitation.SNOW);
		}
	}
}
